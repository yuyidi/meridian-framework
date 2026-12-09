# Meridian Release Automation Implementation Plan

> Historical task sections record the original plan. The “Final whole-branch review fix wave” addendum at the end is authoritative for corrected preflight, Compose, bootstrap, integration, workflow-permission, and rollback behavior.

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Build Milestone 7 so tagged Meridian releases produce immutable images, controlled database migrations, deploy-time health checks, and application rollback tooling.

**Architecture:** The repository gains a shared Bash release library, focused database and deployment scripts, a Compose release overlay, and a tag-triggered GitHub Actions workflow. The release overlay replaces source builds with exact image references, while a separate migration overlay provides the profile-only Flyway service, so migrations run inside the shared Compose network without exposing MySQL or requiring application images.

**Tech Stack:** Bash, Docker Compose v2, Flyway 12.4.0, MySQL 8, GitHub Actions, GHCR, Node's built-in `node:test`, Maven, pnpm, Vite.

**Spec:** `docs/superpowers/specs/2026-12-09-release-automation-design.md`

## Global Constraints

- All release scripts use `set -euo pipefail`.
- Use Docker Compose v2 as `docker compose`; do not use legacy `docker-compose`.
- Pin Flyway to `flyway/flyway:12.4.0-alpine`, matching the application's Flyway dependency.
- Release tags must match `^v[0-9]+\.[0-9]+\.[0-9]+$`.
- Backend and frontend deployments require exact image references.
- Never print or log database passwords.
- Do not automatically reverse database migrations or restore backups.
- Production environment values live in uncommitted `.env.production`.
- The release workflow uses GHCR and the repository's built-in `GITHUB_TOKEN`.
- Scripts must remain testable through command overrides and fake executables; tests must not require GHCR credentials.
- Every task ends with a commit after its tests pass.

---

## Task 1: Shared release library and contract-test harness

**Files:**
- Create: `scripts/lib/release.sh`
- Create: `scripts/tests/release-scripts.test.mjs`
- Modify: `.gitignore: add backups/`

**Interfaces:**
- Consumes: repository root, `.env.production`, Docker CLI.
- Produces:
  - `log MESSAGE`
  - `fail MESSAGE`
  - `load_env FILE`
  - `require_env_file FILE`
  - `require_env NAME [NAME...]`
  - `require_semver TAG`
  - `require_file PATH`
  - `docker_ready`
  - `compose ARGS...`
  - `wait_for_mysql`
  - `image_reference REGISTRY IMAGE_NAME TAG`
  - `sha256_file FILE`
  - `wait_for_http URL LABEL`

### Step 1: Write the failing contract tests

Create `scripts/tests/release-scripts.test.mjs` with this initial content:

```javascript
import test from 'node:test';
import assert from 'node:assert/strict';
import {spawnSync} from 'node:child_process';
import {mkdtempSync, writeFileSync} from 'node:fs';
import {tmpdir} from 'node:os';
import {join} from 'node:path';

const root = join(import.meta.dirname, '..', '..', '..');

function runBash(script) {
  return spawnSync('bash', ['-c', script], {
    cwd: root,
    encoding: 'utf8',
    env: process.env,
  });
}

function runScript(path, args, env = {}) {
  return spawnSync(path, args, {
    cwd: root,
    encoding: 'utf8',
    env: {...process.env, ...env},
  });
}

test('release library accepts semantic version tags', () => {
  const result = runBash('source scripts/lib/release.sh; require_semver v0.1.0');
  assert.equal(result.status, 0, result.stderr);
});

test('release library rejects non-semantic tags', () => {
  const result = runBash('source scripts/lib/release.sh; require_semver 0.1.0');
  assert.equal(result.status, 1);
  assert.match(result.stderr, /Release version must match/);
});

test('release library builds image references', () => {
  const result = runBash(
    'source scripts/lib/release.sh; image_reference ghcr.io/yuyidi meridian-backend v0.1.0'
  );
  assert.equal(result.status, 0, result.stderr);
  assert.equal(result.stdout.trim(), 'ghcr.io/yuyidi/meridian-backend:v0.1.0');
});

test('release library loads an environment file', () => {
  const dir = mkdtempSync(join(tmpdir(), 'meridian-release-'));
  const file = join(dir, 'release.env');
  writeFileSync(file, 'MERIDIAN_TEST_VALUE=loaded\n');
  const result = runBash(
    `source scripts/lib/release.sh; load_env ${JSON.stringify(file)}; test "$MERIDIAN_TEST_VALUE" = loaded`
  );
  assert.equal(result.status, 0, result.stderr);
});

test('release library requires a non-empty environment value', () => {
  const result = runBash(
    'source scripts/lib/release.sh; require_env EMPTY_VALUE; true',
  );
  assert.equal(result.status, 1);
  assert.match(result.stderr, /EMPTY_VALUE is required/);
});

test('shared release library exists', () => {
  const result = runScript('scripts/lib/release.sh');
  assert.equal(result.status, 1);
  assert.match(result.stderr, /must be sourced/);
});
```

Add `backups/` to `.gitignore`:

```text
backups/
```

### Step 2: Run the tests and verify RED

Run:

```bash
node --test scripts/tests/release-scripts.test.mjs
```

Expected: the tests fail because `scripts/lib/release.sh` does not exist.

### Step 3: Implement the shared library

Create `scripts/lib/release.sh`:

```bash
#!/usr/bin/env bash

# Shared functions for Meridian release tooling. This file is sourced, not executed.
if [[ "${BASH_SOURCE[0]}" == "${0}" ]]; then
  echo "scripts/lib/release.sh must be sourced" >&2
  exit 1
fi

MERIDIAN_ROOT="${MERIDIAN_ROOT:-$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)}"
MERIDIAN_ENV_FILE="${MERIDIAN_ENV_FILE:-$MERIDIAN_ROOT/.env.production}"
MERIDIAN_PROD_COMPOSE_FILE="${MERIDIAN_PROD_COMPOSE_FILE:-$MERIDIAN_ROOT/docker-compose.prod.yml}"
MERIDIAN_RELEASE_COMPOSE_FILE="${MERIDIAN_RELEASE_COMPOSE_FILE:-$MERIDIAN_ROOT/docker-compose.release.yml}"

log() {
  printf '[meridian-release] %s\n' "$1"
}

fail() {
  printf '[meridian-release] ERROR: %s\n' "$1" >&2
  exit 1
}

require_file() {
  local file="$1"
  if [[ ! -f "$file" ]]; then
    fail "Required file does not exist: $file"
  fi
}

require_env_file() {
  local file="$1"
  require_file "$file"
  load_env "$file"
}

load_env() {
  local file="$1"
  require_file "$file"
  set -a
  # shellcheck disable=SC1090
  source "$file"
  set +a
}

require_env() {
  local name
  for name in "$@"; do
    if [[ -z "${!name:-}" ]]; then
      fail "$name is required in $MERIDIAN_ENV_FILE"
    fi
  done
}

require_semver() {
  local version="$1"
  if [[ ! "$version" =~ ^v[0-9]+\.[0-9]+\.[0-9]+$ ]]; then
    fail "Release version must match vMAJOR.MINOR.PATCH: $version"
  fi
}

docker_ready() {
  if ! docker info >/dev/null 2>&1; then
    fail "Docker daemon is unavailable. Start Docker and retry."
  fi
}

compose() {
  docker compose \
    -f "$MERIDIAN_PROD_COMPOSE_FILE" \
    -f "$MERIDIAN_RELEASE_COMPOSE_FILE" \
    --env-file "$MERIDIAN_ENV_FILE" \
    "$@"
}

wait_for_mysql() {
  compose up -d mysql

  local attempt
  for ((attempt = 1; attempt <= 60; attempt++)); do
    if compose exec -T mysql mysqladmin ping --silent; then
      log "MySQL is healthy"
      return 0
    fi
    if ((attempt == 60)); then
      fail "MySQL did not become healthy"
    fi
    sleep 2
  done
}

image_reference() {
  local registry="$1"
  local image_name="$2"
  local tag="$3"
  printf '%s/%s:%s\n' "$registry" "$image_name" "$tag"
}

sha256_file() {
  local file="$1"
  if command -v sha256sum >/dev/null 2>&1; then
    sha256sum "$file"
  elif command -v shasum >/dev/null 2>&1; then
    shasum -a 256 "$file"
  else
    fail "Neither sha256sum nor shasum is available"
  fi
}

wait_for_http() {
  local url="$1"
  local label="$2"
  local attempts="${MERIDIAN_HTTP_ATTEMPTS:-60}"
  local interval="${MERIDIAN_HTTP_INTERVAL_SECONDS:-2}"
  local attempt

  for ((attempt = 1; attempt <= attempts; attempt++)); do
    if curl --fail --silent --show-error --max-time 5 "$url" >/dev/null; then
      log "$label is available: $url"
      return 0
    fi
    printf '[meridian-release] Waiting for %s (%d/%d): %s\n' \
      "$label" "$attempt" "$attempts" "$url" >&2
    sleep "$interval"
  done

  fail "$label did not become available: $url"
}
```

Make the library directly executable so its guard test can run it:

```bash
chmod 0755 scripts/lib/release.sh
```

### Step 4: Run the tests and verify GREEN

Run:

```bash
node --test scripts/tests/release-scripts.test.mjs
```

Expected: all tests pass.

### Step 5: Commit

```bash
git add .gitignore scripts/lib/release.sh scripts/tests/release-scripts.test.mjs
git commit -m "feat: add shared release tooling library"
```

---

## Task 2: Database validation, migration, and backup scripts

**Files:**
- Create: `scripts/db-validate.sh`
- Create: `scripts/db-migrate.sh`
- Create: `scripts/db-backup.sh`
- Modify: `scripts/tests/release-scripts.test.mjs`

**Interfaces:**
- Consumes: `scripts/lib/release.sh`, `.env.production`, Compose network, Flyway image.
- Produces:
  - `./scripts/db-validate.sh`
  - `./scripts/db-migrate.sh`
  - `./scripts/db-backup.sh`
  - `backups/meridian-<database>-<timestamp>.sql.gz`
  - `backups/meridian-<database>-<timestamp>.sql.gz.sha256`

### Step 1: Add failing database script tests

Append these tests and helpers to `scripts/tests/release-scripts.test.mjs`:

```javascript
function createExecutable(directory, name, body) {
  const path = join(directory, name);
  writeFileSync(path, `#!/usr/bin/env bash\n${body}\n`);
  chmodSync(path, 0o755);
  return path;
}

function createFakeDocker({output = '', code = 0, inspectDigest = 'ghcr.io/example/image@sha256:fake'}) {
  const dir = mkdtempSync(join(tmpdir(), 'meridian-docker-'));
  const log = join(dir, 'docker.log');
  const docker = createExecutable(dir, 'docker', `
    if [[ "\${1:-}" == "image" && "\${3:-}" == "--format" ]]; then
      echo '${inspectDigest}'
      exit 0
    fi
    printf '%s\\n' "\$*" >> '${log}'
    ${output ? `printf '%s\\n' '${output}'` : ''}
    exit ${code}
  `);
  return {dir, docker, log};
}

function createEnvFile() {
  const dir = mkdtempSync(join(tmpdir(), 'meridian-env-'));
  const file = join(dir, '.env.production');
  writeFileSync(file, [
    'MYSQL_DATABASE=meridian_framework',
    'MYSQL_USER=meridian',
    'MYSQL_PASSWORD=secret-value',
    'MERIDIAN_REGISTRY=ghcr.io/yuyidi',
    'MERIDIAN_BACKEND_IMAGE_NAME=meridian-backend',
    'MERIDIAN_FRONTEND_IMAGE_NAME=meridian-frontend',
    'MERIDIAN_BACKEND_IMAGE=ghcr.io/yuyidi/meridian-backend:v0.1.0',
    'MERIDIAN_FRONTEND_IMAGE=ghcr.io/yuyidi/meridian-frontend:v0.1.0',
    'MERIDIAN_BACKEND_HEALTH_URL=http://fake-backend-health',
    'MERIDIAN_FRONTEND_URL=http://fake-frontend',
  ].join('\n') + '\n');
  return file;
}

test('db-validate runs Flyway validate through the Compose network', () => {
  const envFile = createEnvFile();
  const fake = createFakeDocker();
  const result = runScript('scripts/db-validate.sh', [], {
    PATH: `${fake.dir}:${process.env.PATH}`,
    MERIDIAN_ENV_FILE: envFile,
  });

  assert.equal(result.status, 0, result.stderr);
  const commands = readFileSync(fake.log, 'utf8');
  assert.match(commands, /run --rm --no-deps flyway/);
  assert.match(commands, /-url=jdbc:mysql:\/\/mysql:3306\/meridian_framework/);
  assert.match(commands, / validate$/);
});

test('db-migrate validates, migrates, then validates again', () => {
  const envFile = createEnvFile();
  const fake = createFakeDocker();
  const result = runScript('scripts/db-migrate.sh', [], {
    PATH: `${fake.dir}:${process.env.PATH}`,
    MERIDIAN_ENV_FILE: envFile,
  });

  assert.equal(result.status, 0, result.stderr);
  const commands = readFileSync(fake.log, 'utf8');
  const flywayCalls = commands.split('\n').filter(line => line.includes(' flyway '));
  assert.equal(flywayCalls.length, 3);
  assert.match(flywayCalls[0], / flyway validate$/);
  assert.match(flywayCalls[1], / flyway migrate$/);
  assert.match(flywayCalls[2], / flyway validate$/);
});

test('db-migrate can skip only the first validation', () => {
  const envFile = createEnvFile();
  const fake = createFakeDocker();
  const result = runScript('scripts/db-migrate.sh', [], {
    PATH: `${fake.dir}:${process.env.PATH}`,
    MERIDIAN_ENV_FILE: envFile,
    MERIDIAN_SKIP_PREVALIDATE: 'true',
  });

  assert.equal(result.status, 0, result.stderr);
  const commands = readFileSync(fake.log, 'utf8');
  const flywayCalls = commands.split('\n').filter(line => line.includes(' flyway '));
  assert.equal(flywayCalls.length, 2);
  assert.match(flywayCalls[0], / flyway migrate$/);
  assert.match(flywayCalls[1], / flyway validate$/);
});

test('db-backup writes gzip output and checksum', () => {
  const envFile = createEnvFile();
  const fake = createFakeDocker({output: '-- fake database dump --'});
  const backupDir = mkdtempSync(join(tmpdir(), 'meridian-backup-'));
  const result = runScript('scripts/db-backup.sh', [], {
    PATH: `${fake.dir}:${process.env.PATH}`,
    MERIDIAN_ENV_FILE: envFile,
    MERIDIAN_BACKUP_DIR: backupDir,
  });

  assert.equal(result.status, 0, result.stderr);
  const files = readdirSync(backupDir);
  assert.equal(files.length, 2);
  assert.ok(files.some(file => file.endsWith('.sql.gz')));
  assert.ok(files.some(file => file.endsWith('.sql.gz.sha256')));
  assert.match(result.stdout, /Database backup written/);
});

test('database scripts do not expose the database password', () => {
  const envFile = createEnvFile();
  const fake = createFakeDocker();
  const validate = runScript('scripts/db-validate.sh', [], {
    PATH: `${fake.dir}:${process.env.PATH}`,
    MERIDIAN_ENV_FILE: envFile,
  });
  const migrate = runScript('scripts/db-migrate.sh', [], {
    PATH: `${fake.dir}:${process.env.PATH}`,
    MERIDIAN_ENV_FILE: envFile,
  });
  const backup = runScript('scripts/db-backup.sh', [], {
    PATH: `${fake.dir}:${process.env.PATH}`,
    MERIDIAN_ENV_FILE: envFile,
    MERIDIAN_BACKUP_DIR: mkdtempSync(join(tmpdir(), 'meridian-backup-')),
  });

  assert.equal(validate.status, 0, validate.stderr);
  assert.equal(migrate.status, 0, migrate.stderr);
  assert.equal(backup.status, 0, backup.stderr);
  const output = `${validate.stdout}${validate.stderr}${migrate.stdout}${migrate.stderr}`;
  assert.doesNotMatch(output, /secret-value/);
  const commands = readFileSync(fake.log, 'utf8');
  assert.doesNotMatch(commands, /secret-value/);
});
```

Add the required imports at the top of the test file:

```javascript
import {chmodSync, readdirSync, readFileSync} from 'node:fs';
```

### Step 2: Run the tests and verify RED

Run:

```bash
node --test scripts/tests/release-scripts.test.mjs
```

Expected: database tests fail because the three scripts do not exist.

### Step 3: Implement `scripts/db-validate.sh`

Create the script:

```bash
#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck disable=SC1091
source "$SCRIPT_DIR/lib/release.sh"

require_env_file "$MERIDIAN_ENV_FILE"
require_env MYSQL_DATABASE MYSQL_USER MYSQL_PASSWORD
require_file "$MERIDIAN_ROOT/backend/meridian-server/src/main/resources/db/migration"
docker_ready
wait_for_mysql

log "Validating database migrations"
compose run --rm --no-deps flyway validate
log "Database migration validation passed"
```

Make it executable:

```bash
chmod 0755 scripts/db-validate.sh
```

### Step 4: Implement `scripts/db-migrate.sh`

Create the script:

```bash
#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck disable=SC1091
source "$SCRIPT_DIR/lib/release.sh"

require_env_file "$MERIDIAN_ENV_FILE"
require_env MYSQL_DATABASE MYSQL_USER MYSQL_PASSWORD
require_file "$MERIDIAN_ROOT/backend/meridian-server/src/main/resources/db/migration"
docker_ready
wait_for_mysql

if [[ "${MERIDIAN_SKIP_PREVALIDATE:-false}" != "true" ]]; then
  log "Validating database before migration"
  compose run --rm --no-deps flyway validate
else
  log "Skipping pre-migration validation by explicit request"
fi

log "Applying database migrations"
compose run --rm --no-deps flyway migrate

log "Validating database after migration"
compose run --rm --no-deps flyway validate
log "Database migrations applied and validated"
```

Make it executable:

```bash
chmod 0755 scripts/db-migrate.sh
```

### Step 5: Implement `scripts/db-backup.sh`

Create the script:

```bash
#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck disable=SC1091
source "$SCRIPT_DIR/lib/release.sh"

require_env_file "$MERIDIAN_ENV_FILE"
require_env MYSQL_DATABASE MYSQL_USER MYSQL_PASSWORD
docker_ready
wait_for_mysql

backup_dir="${MERIDIAN_BACKUP_DIR:-$MERIDIAN_ROOT/backups}"
mkdir -p "$backup_dir"
timestamp="$(date -u +%Y%m%dT%H%M%SZ)"
archive="$backup_dir/meridian-$MYSQL_DATABASE-$timestamp.sql.gz"

log "Creating database backup: $archive"
compose exec -T mysql sh -c \
  'MYSQL_PWD="$MYSQL_PASSWORD" exec mysqldump --single-transaction --quick --lock-tables=false --routines --events --triggers -h127.0.0.1 -u"$MYSQL_USER" "$MYSQL_DATABASE"' \
  | gzip -c > "$archive"

sha256_file "$archive" > "$archive.sha256"
log "Database backup written: $archive"
log "Database backup checksum: $archive.sha256"
```

Make it executable:

```bash
chmod 0755 scripts/db-backup.sh
```

### Step 6: Run the tests and verify GREEN

Run:

```bash
node --test scripts/tests/release-scripts.test.mjs
for script in \
  scripts/db-validate.sh \
  scripts/db-migrate.sh \
  scripts/db-backup.sh
do
  bash -n "$script" || exit 1
done
```

Expected: all Node tests pass and all Bash syntax checks exit zero.

### Step 7: Commit

```bash
git add scripts/db-validate.sh scripts/db-migrate.sh scripts/db-backup.sh scripts/tests/release-scripts.test.mjs
git commit -m "feat: add controlled database release scripts"
```

---

## Task 3: Release Compose overlay, deployment, and rollback

**Files:**
- Create: `docker-compose.release.yml`
- Create: `scripts/release-deploy.sh`
- Create: `scripts/release-rollback.sh`
- Modify: `scripts/tests/release-scripts.test.mjs`

**Interfaces:**
- Consumes: `scripts/lib/release.sh`, `scripts/db-validate.sh`, `scripts/db-migrate.sh`, `scripts/db-backup.sh`, `.env.production`.
- Produces:
  - `docker compose -f docker-compose.prod.yml -f docker-compose.release.yml`
  - `./scripts/release-deploy.sh v0.1.0`
  - `./scripts/release-rollback.sh v0.1.0`
  - A profile-only `flyway` service on the release network.

### Step 1: Add failing release Compose and script tests

Append these tests to `scripts/tests/release-scripts.test.mjs`:

```javascript
function createFakeCurl({code = 0} = {}) {
  const dir = mkdtempSync(join(tmpdir(), 'meridian-curl-'));
  const curl = createExecutable(dir, 'curl', `exit ${code}`);
  return {dir, curl};
}

function createFullFakeCommandEnvironment() {
  const docker = createFakeDocker();
  const curl = createFakeCurl();
  const envFile = createEnvFile();
  return {
    env: {
      PATH: `${docker.dir}:${curl.dir}:${process.env.PATH}`,
      MERIDIAN_ENV_FILE: envFile,
    },
    docker,
  };
}

test('release deploy validates version and executes migration before image deployment', () => {
  const fake = createFullFakeCommandEnvironment();
  const result = runScript('scripts/release-deploy.sh', ['v0.1.0'], fake.env);

  assert.equal(result.status, 0, result.stderr);
  const commands = readFileSync(fake.docker.log, 'utf8');
  const migrationIndex = commands.indexOf('run --rm --no-deps flyway validate');
  const pullIndex = commands.indexOf('pull backend frontend');
  const upIndex = commands.indexOf('up -d backend frontend');
  assert.ok(migrationIndex >= 0, commands);
  assert.ok(pullIndex > migrationIndex, commands);
  assert.ok(upIndex > pullIndex, commands);
  assert.match(result.stdout, /Deployed Meridian v0.1.0/);
});

test('release deploy rejects an invalid version', () => {
  const fake = createFullFakeCommandEnvironment();
  const result = runScript('scripts/release-deploy.sh', ['0.1.0'], fake.env);

  assert.equal(result.status, 1);
  assert.match(result.stderr, /Release version must match/);
});

test('release rollback deploys a prior image set without database migration', () => {
  const fake = createFullFakeCommandEnvironment();
  const result = runScript('scripts/release-rollback.sh', ['v0.1.0'], fake.env);

  assert.equal(result.status, 0, result.stderr);
  const commands = readFileSync(fake.docker.log, 'utf8');
  assert.doesNotMatch(commands, / flyway /);
  assert.match(commands, /pull backend frontend/);
  assert.match(commands, /up -d backend frontend/);
  assert.match(result.stdout, /Rolled back application images to v0.1.0/);
});

test('release rollback rejects an invalid version', () => {
  const fake = createFullFakeCommandEnvironment();
  const result = runScript('scripts/release-rollback.sh', ['latest'], fake.env);

  assert.equal(result.status, 1);
  assert.match(result.stderr, /Release version must match/);
});
```

### Step 2: Run the tests and verify RED

Run:

```bash
node --test scripts/tests/release-scripts.test.mjs
```

Expected: new deployment and rollback tests fail because the scripts and overlay do not exist.

### Step 3: Implement the release Compose overlay

Create `docker-compose.release.yml`:

```yaml
name: meridian-release

services:
  backend:
    build: !reset null
    image: ${MERIDIAN_BACKEND_IMAGE:?MERIDIAN_BACKEND_IMAGE is required}

  frontend:
    build: !reset null
    image: ${MERIDIAN_FRONTEND_IMAGE:?MERIDIAN_FRONTEND_IMAGE is required}

  flyway:
    image: flyway/flyway:12.4.0-alpine
    profiles:
      - tools
    environment:
      FLYWAY_URL: jdbc:mysql://mysql:3306/${MYSQL_DATABASE:?MYSQL_DATABASE is required}
      FLYWAY_USER: ${MYSQL_USER:?MYSQL_USER is required}
      FLYWAY_PASSWORD: ${MYSQL_PASSWORD:?MYSQL_PASSWORD is required}
    volumes:
      - ./backend/meridian-server/src/main/resources/db/migration:/flyway/sql:ro
```

Validate the merged file with non-secret dummy values:

```bash
MERIDIAN_BACKEND_IMAGE=ghcr.io/yuyidi/meridian-backend:v0.1.0 \
MERIDIAN_FRONTEND_IMAGE=ghcr.io/yuyidi/meridian-frontend:v0.1.0 \
docker compose \
  -f docker-compose.prod.yml \
  -f docker-compose.release.yml \
  --env-file .env.example \
  config --quiet
```

Expected: exit zero.

If this Docker Compose version rejects `!reset null`, replace the two `build` entries with the lowest-duplication form supported by the installed Compose version, keep `image`, and repeat the validation. The implementation must not proceed with a configuration that still triggers a source build.

### Step 4: Implement `scripts/release-deploy.sh`

Create the script:

```bash
#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck disable=SC1091
source "$SCRIPT_DIR/lib/release.sh"

version="${1:-}"
require_semver "$version"
require_env_file "$MERIDIAN_ENV_FILE"
require_env \
  MYSQL_DATABASE \
  MYSQL_USER \
  MYSQL_PASSWORD \
  MERIDIAN_REGISTRY \
  MERIDIAN_BACKEND_IMAGE_NAME \
  MERIDIAN_FRONTEND_IMAGE_NAME \
  MERIDIAN_BACKEND_HEALTH_URL \
  MERIDIAN_FRONTEND_URL

backend_image="$(image_reference \
  "$MERIDIAN_REGISTRY" "$MERIDIAN_BACKEND_IMAGE_NAME" "$version")"
frontend_image="$(image_reference \
  "$MERIDIAN_REGISTRY" "$MERIDIAN_FRONTEND_IMAGE_NAME" "$version")"
export MERIDIAN_BACKEND_IMAGE="$backend_image"
export MERIDIAN_FRONTEND_IMAGE="$frontend_image"

log "Preparing Meridian release $version"
docker_ready
compose config --quiet
log "Release Compose configuration is valid"
wait_for_mysql

if [[ "${MERIDIAN_SKIP_BACKUP:-false}" != "true" ]]; then
  "$SCRIPT_DIR/db-backup.sh"
else
  log "Skipping database backup by explicit request"
fi

"$SCRIPT_DIR/db-validate.sh"
"$SCRIPT_DIR/db-migrate.sh"

log "Pulling release images"
compose pull backend frontend
compose up -d backend frontend

wait_for_http "$MERIDIAN_BACKEND_HEALTH_URL" "Backend health endpoint"

if [[ "${MERIDIAN_SKIP_FRONTEND_CHECK:-false}" != "true" ]]; then
  wait_for_http "$MERIDIAN_FRONTEND_URL" "Frontend endpoint"
else
  log "Skipping frontend verification by explicit request"
fi

backend_digest="$(docker image inspect --format '{{index .RepoDigests 0}}' "$backend_image")"
frontend_digest="$(docker image inspect --format '{{index .RepoDigests 0}}' "$frontend_image")"

log "Backend image: $backend_digest"
log "Frontend image: $frontend_digest"
log "Deployed Meridian $version"
```

Make it executable:

```bash
chmod 0755 scripts/release-deploy.sh
```

### Step 5: Implement `scripts/release-rollback.sh`

Create the script:

```bash
#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck disable=SC1091
source "$SCRIPT_DIR/lib/release.sh"

version="${1:-}"
require_semver "$version"
require_env_file "$MERIDIAN_ENV_FILE"
require_env \
  MERIDIAN_REGISTRY \
  MERIDIAN_BACKEND_IMAGE_NAME \
  MERIDIAN_FRONTEND_IMAGE_NAME \
  MERIDIAN_BACKEND_HEALTH_URL \
  MERIDIAN_FRONTEND_URL

backend_image="$(image_reference \
  "$MERIDIAN_REGISTRY" "$MERIDIAN_BACKEND_IMAGE_NAME" "$version")"
frontend_image="$(image_reference \
  "$MERIDIAN_REGISTRY" "$MERIDIAN_FRONTEND_IMAGE_NAME" "$version")"
export MERIDIAN_BACKEND_IMAGE="$backend_image"
export MERIDIAN_FRONTEND_IMAGE="$frontend_image"

log "Rolling back application images to $version"
log "Database migrations are not changed by this command"
docker_ready
compose config --quiet

log "Pulling rollback images"
compose pull backend frontend
compose up -d backend frontend

wait_for_http "$MERIDIAN_BACKEND_HEALTH_URL" "Backend health endpoint"

if [[ "${MERIDIAN_SKIP_FRONTEND_CHECK:-false}" != "true" ]]; then
  wait_for_http "$MERIDIAN_FRONTEND_URL" "Frontend endpoint"
else
  log "Skipping frontend verification by explicit request"
fi

log "Rolled back application images to $version"
log "If a migration was applied, choose forward fix, compatible rollback, or explicit backup restore"
```

Make it executable:

```bash
chmod 0755 scripts/release-rollback.sh
```

### Step 6: Run the tests and verify GREEN

Run:

```bash
node --test scripts/tests/release-scripts.test.mjs
for script in \
  scripts/release-deploy.sh \
  scripts/release-rollback.sh
do
  bash -n "$script" || exit 1
done
MERIDIAN_BACKEND_IMAGE=ghcr.io/yuyidi/meridian-backend:v0.1.0 \
MERIDIAN_FRONTEND_IMAGE=ghcr.io/yuyidi/meridian-frontend:v0.1.0 \
docker compose \
  -f docker-compose.prod.yml \
  -f docker-compose.release.yml \
  --env-file .env.example \
  config --quiet
```

Expected: all tests and syntax checks pass, and merged Compose configuration is valid.

### Step 7: Commit

```bash
git add docker-compose.release.yml scripts/release-deploy.sh scripts/release-rollback.sh scripts/tests/release-scripts.test.mjs
git commit -m "feat: add release deployment and rollback tooling"
```

---

## Task 4: GitHub Actions release workflow and CI contracts

**Files:**
- Create: `.github/workflows/release.yml`
- Modify: `.github/workflows/ci.yml`

**Interfaces:**
- Consumes: Git tag, backend/frontend build contexts, migration directory.
- Produces:
  - GHCR backend and frontend images with version and SHA tags.
  - GHCR `latest` tags after verification.
  - GitHub Release with migration bundle and checksum.

### Step 1: Add failing workflow syntax test

Append this test to `scripts/tests/release-scripts.test.mjs`:

```javascript
test('release workflow is syntactically valid YAML', () => {
  const result = spawnSync('ruby', [
    '-e',
    'require "yaml"; YAML.load_file(".github/workflows/release.yml")',
  ], {cwd: root, encoding: 'utf8'});

  assert.equal(result.status, 0, result.stderr);
});
```

Run:

```bash
node --test scripts/tests/release-scripts.test.mjs
```

Expected: the workflow test fails because `.github/workflows/release.yml` does not exist.

### Step 2: Implement the release workflow

Create `.github/workflows/release.yml`:

```yaml
name: Release

on:
  push:
    tags:
      - "v*"

permissions:
  contents: write
  packages: write

env:
  REGISTRY: ghcr.io

jobs:
  verify:
    runs-on: ubuntu-latest
    steps:
      - name: Check out release tag
        uses: actions/checkout@v4
        with:
          fetch-depth: 0

      - name: Validate release tag
        run: |
          if [[ ! "${GITHUB_REF_NAME}" =~ ^v[0-9]+\.[0-9]+\.[0-9]+$ ]]; then
            echo "Release tags must match vMAJOR.MINOR.PATCH" >&2
            exit 1
          fi

      - name: Set up Java
        uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: "17"
          cache: maven

      - name: Verify backend
        working-directory: backend
        run: ./mvnw verify

      - name: Set up pnpm
        uses: pnpm/action-setup@v4
        with:
          version: 9.9.0

      - name: Set up Node
        uses: actions/setup-node@v4
        with:
          node-version: "22"
          cache: pnpm
          cache-dependency-path: frontend/pnpm-lock.yaml

      - name: Install frontend dependencies
        working-directory: frontend
        run: pnpm install --frozen-lockfile

      - name: Lint frontend
        working-directory: frontend
        run: pnpm lint

      - name: Test frontend
        working-directory: frontend
        run: pnpm test

      - name: Typecheck frontend
        working-directory: frontend
        run: pnpm typecheck

      - name: Build frontend
        working-directory: frontend
        run: pnpm build

      - name: Validate release Compose
        env:
          MERIDIAN_BACKEND_IMAGE: ghcr.io/yuyidi/meridian-backend:v0.0.0
          MERIDIAN_FRONTEND_IMAGE: ghcr.io/yuyidi/meridian-frontend:v0.0.0
        run: |
          docker compose \
            -f docker-compose.prod.yml \
            -f docker-compose.release.yml \
            --env-file .env.example \
            config --quiet

      - name: Verify release script contracts
        run: node --test scripts/tests/release-scripts.test.mjs

  images:
    runs-on: ubuntu-latest
    needs: verify
    steps:
      - name: Check out release tag
        uses: actions/checkout@v4

      - name: Prepare release metadata
        run: |
          echo "VERSION=${GITHUB_REF_NAME}" >> "$GITHUB_ENV"
          echo "SHORT_SHA=${GITHUB_SHA::12}" >> "$GITHUB_ENV"
          echo "IMAGE_NAMESPACE=${GITHUB_REPOSITORY_OWNER,,}" >> "$GITHUB_ENV"

      - name: Set up Docker Buildx
        uses: docker/setup-buildx-action@v3

      - name: Log in to GHCR
        uses: docker/login-action@v3
        with:
          registry: ${{ env.REGISTRY }}
          username: ${{ github.actor }}
          password: ${{ secrets.GITHUB_TOKEN }}

      - name: Build and push backend image
        uses: docker/build-push-action@v6
        with:
          context: ./backend
          push: true
          tags: |
            ${{ env.REGISTRY }}/${{ env.IMAGE_NAMESPACE }}/meridian-backend:${{ env.VERSION }}
            ${{ env.REGISTRY }}/${{ env.IMAGE_NAMESPACE }}/meridian-backend:${{ env.SHORT_SHA }}

      - name: Build and push frontend image
        uses: docker/build-push-action@v6
        with:
          context: ./frontend
          push: true
          tags: |
            ${{ env.REGISTRY }}/${{ env.IMAGE_NAMESPACE }}/meridian-frontend:${{ env.VERSION }}
            ${{ env.REGISTRY }}/${{ env.IMAGE_NAMESPACE }}/meridian-frontend:${{ env.SHORT_SHA }}

  latest:
    runs-on: ubuntu-latest
    needs: images
    steps:
      - name: Check out release tag
        uses: actions/checkout@v4

      - name: Prepare release metadata
        run: |
          echo "VERSION=${GITHUB_REF_NAME}" >> "$GITHUB_ENV"
          echo "IMAGE_NAMESPACE=${GITHUB_REPOSITORY_OWNER,,}" >> "$GITHUB_ENV"

      - name: Set up Docker Buildx
        uses: docker/setup-buildx-action@v3

      - name: Log in to GHCR
        uses: docker/login-action@v3
        with:
          registry: ${{ env.REGISTRY }}
          username: ${{ github.actor }}
          password: ${{ secrets.GITHUB_TOKEN }}

      - name: Publish backend latest tag
        uses: docker/build-push-action@v6
        with:
          context: ./backend
          push: true
          tags: ${{ env.REGISTRY }}/${{ env.IMAGE_NAMESPACE }}/meridian-backend:latest

      - name: Publish frontend latest tag
        uses: docker/build-push-action@v6
        with:
          context: ./frontend
          push: true
          tags: ${{ env.REGISTRY }}/${{ env.IMAGE_NAMESPACE }}/meridian-frontend:latest

  release:
    runs-on: ubuntu-latest
    needs: latest
    steps:
      - name: Check out release tag
        uses: actions/checkout@v4

      - name: Prepare release metadata
        run: |
          echo "VERSION=${GITHUB_REF_NAME}" >> "$GITHUB_ENV"
          echo "SHORT_SHA=${GITHUB_SHA::12}" >> "$GITHUB_ENV"
          echo "IMAGE_NAMESPACE=${GITHUB_REPOSITORY_OWNER,,}" >> "$GITHUB_ENV"

      - name: Build migration bundle
        run: |
          mkdir -p release-assets
          tar -czf "release-assets/meridian-migrations-${GITHUB_REF_NAME}.tar.gz" \
            -C backend/meridian-server/src/main/resources/db/migration .

      - name: Generate migration checksum
        run: |
          cd release-assets
          sha256sum "meridian-migrations-${GITHUB_REF_NAME}.tar.gz" \
            > "meridian-migrations-${GITHUB_REF_NAME}.tar.gz.sha256"

      - name: Create GitHub Release
        uses: softprops/action-gh-release@v2
        with:
          tag_name: ${{ env.VERSION }}
          name: ${{ env.VERSION }}
          generate_release_notes: true
          files: |
            release-assets/meridian-migrations-${{ env.VERSION }}.tar.gz
            release-assets/meridian-migrations-${{ env.VERSION }}.tar.gz.sha256
```

### Step 3: Add release contracts to CI

Add this job to `.github/workflows/ci.yml`:

```yaml
  release-contracts:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-node@v4
        with:
          node-version: "22"
      - name: Run release script tests
        run: node --test scripts/tests/release-scripts.test.mjs
      - name: Check shell syntax
        run: |
          bash -n scripts/lib/release.sh
          bash -n scripts/db-validate.sh
          bash -n scripts/db-migrate.sh
          bash -n scripts/db-backup.sh
          bash -n scripts/release-deploy.sh
          bash -n scripts/release-rollback.sh
      - name: Validate workflow YAML
        run: |
          ruby -e 'require "yaml"; YAML.load_file(".github/workflows/ci.yml")'
          ruby -e 'require "yaml"; YAML.load_file(".github/workflows/release.yml")'
      - name: Validate release Compose
        env:
          MERIDIAN_BACKEND_IMAGE: ghcr.io/yuyidi/meridian-backend:v0.1.0
          MERIDIAN_FRONTEND_IMAGE: ghcr.io/yuyidi/meridian-frontend:v0.1.0
        run: |
          docker compose \
            -f docker-compose.prod.yml \
            -f docker-compose.release.yml \
            --env-file .env.example \
            config --quiet
```

### Step 4: Run the tests and verify GREEN

Run:

```bash
node --test scripts/tests/release-scripts.test.mjs
for script in \
  scripts/lib/release.sh \
  scripts/db-validate.sh \
  scripts/db-migrate.sh \
  scripts/db-backup.sh \
  scripts/release-deploy.sh \
  scripts/release-rollback.sh
do
  bash -n "$script" || exit 1
done
ruby -e 'require "yaml"; YAML.load_file(".github/workflows/ci.yml"); YAML.load_file(".github/workflows/release.yml")'
MERIDIAN_BACKEND_IMAGE=ghcr.io/yuyidi/meridian-backend:v0.1.0 \
MERIDIAN_FRONTEND_IMAGE=ghcr.io/yuyidi/meridian-frontend:v0.1.0 \
docker compose \
  -f docker-compose.prod.yml \
  -f docker-compose.release.yml \
  --env-file .env.example \
  config --quiet
```

Expected: every command exits zero.

### Step 5: Commit

```bash
git add .github/workflows/release.yml .github/workflows/ci.yml scripts/tests/release-scripts.test.mjs
git commit -m "ci: add tag-driven release automation"
```

---

## Task 5: Environment contract, documentation, and final verification

**Files:**
- Modify: `.env.example`
- Create: `docs/release.md`
- Modify: `docs/deployment.md`
- Modify: `docs/known-limitations.md`
- Modify: `scripts/tests/release-scripts.test.mjs`

**Interfaces:**
- Consumes: all release scripts, release workflow, and Compose overlay.
- Produces: documented environment contract, release runbook, rollback decision matrix, and updated operational status.

### Step 1: Add failing environment-contract test

Append this test to `scripts/tests/release-scripts.test.mjs`:

```javascript
test('environment example documents the release contract', () => {
  const content = readFileSync('.env.example', 'utf8');
  [
    'MYSQL_DATABASE=',
    'MYSQL_USER=',
    'MYSQL_PASSWORD=',
    'MERIDIAN_REGISTRY=',
    'MERIDIAN_BACKEND_IMAGE_NAME=',
    'MERIDIAN_FRONTEND_IMAGE_NAME=',
    'MERIDIAN_BACKEND_IMAGE=',
    'MERIDIAN_FRONTEND_IMAGE=',
    'MERIDIAN_BACKEND_HEALTH_URL=',
    'MERIDIAN_FRONTEND_URL=',
    'MERIDIAN_BACKUP_DIR=',
  ].forEach(required => {
    assert.ok(content.includes(required), `Missing ${required}`);
  });
});
```

Run:

```bash
node --test scripts/tests/release-scripts.test.mjs
```

Expected: the new environment test fails because `.env.example` does not yet document the release contract.

### Step 2: Update `.env.example`

Replace the file content with:

```dotenv
# Database
MYSQL_HOST=127.0.0.1
MYSQL_PORT=33061
MYSQL_DATABASE=meridian_framework
MYSQL_USER=meridian
MYSQL_PASSWORD=meridian_local_password
MYSQL_ROOT_PASSWORD=meridian_local_root_password

# Application security
SPRING_PROFILES_ACTIVE=dev
MERIDIAN_WEB_CORS_ALLOWED_ORIGINS=http://localhost:5173
MERIDIAN_WEB_CORS_ALLOW_CREDENTIALS=true
APP_SECURITY_JWT_SECRET=change-this-secret-before-any-real-deployment-change-this

# Token lifetimes and initial administrator
MERIDIAN_ACCESS_TOKEN_TTL_SECONDS=7200
MERIDIAN_REFRESH_TOKEN_TTL_SECONDS=604800
MERIDIAN_INITIAL_ADMIN_USERNAME=admin
# Generate a strong local-only value, e.g.: openssl rand -base64 32
MERIDIAN_INITIAL_ADMIN_PASSWORD=

# Release images
MERIDIAN_REGISTRY=ghcr.io/yuyidi
MERIDIAN_BACKEND_IMAGE_NAME=meridian-backend
MERIDIAN_FRONTEND_IMAGE_NAME=meridian-frontend
MERIDIAN_BACKEND_IMAGE=
MERIDIAN_FRONTEND_IMAGE=

# Release verification
MERIDIAN_BACKEND_HEALTH_URL=http://127.0.0.1:8081/api/health
MERIDIAN_FRONTEND_URL=http://127.0.0.1:8081/

# Database backups
MERIDIAN_BACKUP_DIR=backups
```

### Step 3: Create `docs/release.md`

Create the release runbook with these required sections and commands:

```markdown
# Meridian Release Runbook

## Prerequisites

- Docker Engine and Docker Compose v2 are running.
- Git is installed.
- `.env.production` exists and is not committed.
- Required values are set in `.env.production`.
- The release images are published to GHCR.

## Versioning

Release tags use `vMAJOR.MINOR.PATCH`:

```bash
git tag v0.1.0
git push origin v0.1.0
```

The tag triggers `.github/workflows/release.yml`.

## Verify before release

From the repository root:

```bash
cd backend && ./mvnw verify
cd ../frontend && pnpm install --frozen-lockfile && pnpm lint && pnpm test && pnpm typecheck && pnpm build
cd ..
node --test scripts/tests/release-scripts.test.mjs
for script in \
  scripts/lib/release.sh \
  scripts/db-validate.sh \
  scripts/db-migrate.sh \
  scripts/db-backup.sh \
  scripts/release-deploy.sh \
  scripts/release-rollback.sh
do
  bash -n "$script" || exit 1
done
```

## Publish a release

Push a semantic-version tag. GitHub Actions will:

1. Verify backend and frontend.
2. Build and push backend and frontend images.
3. Tag images with the release version and commit SHA.
4. Publish `latest` only after verification.
5. Create a GitHub Release.
6. Attach the migration bundle and SHA-256 checksum.

## Deploy a release

```bash
./scripts/release-deploy.sh v0.1.0
```

The script:

1. Validates the version and environment.
2. Starts MySQL.
3. Creates a database backup unless `MERIDIAN_SKIP_BACKUP=true`.
4. Validates migrations.
5. Applies migrations.
6. Pulls exact release images.
7. Starts backend and frontend.
8. Verifies backend health.
9. Verifies the frontend unless `MERIDIAN_SKIP_FRONTEND_CHECK=true`.

## Validate or migrate manually

```bash
./scripts/db-validate.sh
./scripts/db-migrate.sh
```

## Create a database backup

```bash
./scripts/db-backup.sh
```

The archive and checksum are written to `MERIDIAN_BACKUP_DIR`, defaulting to `backups/`.

## Roll back application images

```bash
./scripts/release-rollback.sh v0.1.0
```

This command does not modify database schema or Flyway history.

## Database rollback decision matrix

| Situation | Safe action |
| --- | --- |
| No migration was applied | Run `release-rollback.sh` with the previous release. |
| Migration is backward compatible | Run `release-rollback.sh` after confirming compatibility. |
| Migration is not backward compatible | Choose a forward fix or explicitly restore the pre-migration backup. |
| Data written after migration must be retained | Prefer a forward fix. |

## Explicit backup restore

Restore is intentionally manual. Stop application writes, verify the backup checksum, restore the database with MySQL tooling, and then deploy a compatible application image. The release scripts never automatically restore a database.

## Troubleshooting

- `Docker daemon is unavailable`: start Docker and retry.
- Compose validation fails: verify both image variables and `.env.production`.
- Flyway validation fails: do not deploy; inspect `flyway_schema_history`.
- Backend health fails: inspect backend logs and `/api/health`.
- Frontend fails: inspect Nginx logs and the frontend URL.
- GHCR pull fails: verify image tag and registry credentials.
```

### Step 4: Update deployment documentation

Add a release-image section to `docs/deployment.md`:

```markdown
## Deploy a published release image

Copy `.env.example` to `.env.production`, set production values, then run:

```bash
./scripts/release-deploy.sh v0.1.0
```

The release overlay, `docker-compose.release.yml`, replaces source builds with the exact images from `MERIDIAN_BACKEND_IMAGE` and `MERIDIAN_FRONTEND_IMAGE`. Database migration is executed before backend deployment through the profile-only Flyway service.

For the full release process, see [release.md](release.md).
```

### Step 5: Update known limitations

In `docs/known-limitations.md`, replace `DP-OPS-002` with a closed entry:

```markdown
| `DP-OPS-002` | Closed | CD/release automation was incomplete. | Tag-driven release workflow, immutable image publication, migration validation/migration scripts, deployment health checks, application rollback, and release documentation now exist. First real tag and target-server execution remain the operational acceptance steps. |
```

Add this boundary:

```markdown
| `DP-BOUND-007` | Accepted | Database restore is manual. | Application rollback is image-only. If a migration is not backward compatible, the operator must choose a forward fix or explicitly restore a pre-migration backup. |
```

### Step 6: Run complete repository verification

Run:

```bash
node --test scripts/tests/release-scripts.test.mjs
for script in \
  scripts/lib/release.sh \
  scripts/db-validate.sh \
  scripts/db-migrate.sh \
  scripts/db-backup.sh \
  scripts/release-deploy.sh \
  scripts/release-rollback.sh
do
  bash -n "$script" || exit 1
done
ruby -e 'require "yaml"; YAML.load_file(".github/workflows/ci.yml"); YAML.load_file(".github/workflows/release.yml")'
MERIDIAN_BACKEND_IMAGE=ghcr.io/yuyidi/meridian-backend:v0.1.0 \
MERIDIAN_FRONTEND_IMAGE=ghcr.io/yuyidi/meridian-frontend:v0.1.0 \
docker compose \
  -f docker-compose.prod.yml \
  -f docker-compose.release.yml \
  --env-file .env.example \
  config --quiet
cd backend && ./mvnw verify
cd ../frontend && pnpm lint && pnpm test && pnpm typecheck && pnpm build
```

Expected: every command exits zero.

### Step 7: Commit documentation

```bash
git add .env.example docs/release.md docs/deployment.md docs/known-limitations.md scripts/tests/release-scripts.test.mjs
git commit -m "docs: document Meridian release and rollback process"
```

---

## Final Integration Checklist

- [ ] `main` is synchronized with `origin/main`.
- [ ] The release library and all six scripts pass contract tests.
- [ ] All release scripts pass `bash -n`.
- [ ] `docker-compose.release.yml` passes merged configuration validation.
- [ ] CI has a `release-contracts` job.
- [ ] Tag-triggered release workflow exists and parses as YAML.
- [ ] `.env.example` documents every release variable.
- [ ] `docs/release.md` documents deployment, migration, backup, rollback, and restore boundaries.
- [ ] `docs/known-limitations.md` closes `DP-OPS-002`.
- [ ] Full backend verification passes.
- [ ] Full frontend verification passes.
- [ ] No production secret is committed.
- [ ] Work is committed on `milestone-7-release-automation`.
- [ ] A real semantic-version tag is created only after the user approves the first release.

---

## Final whole-branch review fix wave (2026-12-10)

This addendum supersedes any earlier release-runbook wording that predates the final whole-branch review. It keeps the original task history and records the correction wave required for Milestone 7.

### Scope

Address all seven Important findings and the five practical Minor findings:

1. Preflight clean-tag/source consistency and image availability before any database mutation; resolve and deploy immutable image digests.
2. Split database migration Compose usage from application image interpolation.
3. Use one explicit Compose project name for base, database, and application paths.
4. Add explicit first-run bootstrap mode to deployment and migration.
5. Add real MySQL 8 plus Flyway integration coverage.
6. Apply job-scoped workflow permissions, disable checkout credential persistence, pin actions, and retag `latest` without rebuilding.
7. Require `MERIDIAN_CONFIRM_SCHEMA_COMPATIBLE=true` before rollback image pull or start.
8. Document Compose-network MySQL semantics, require HTTP 200, preserve unexpected-command exit context, make backups atomic and mode 0600, and keep passwords out of logs.

### Implementation contract

- Add `docker-compose.migration.yml` for the pinned `flyway/flyway:12.4.0-alpine` service.
- Keep `docker-compose.release.yml` responsible only for exact backend/frontend image overrides.
- Use `MERIDIAN_COMPOSE_PROJECT_NAME` (default `meridian-production`) in both Compose paths.
- Use `DOCKER`, `GIT`, and `CURL` command overrides in tests; do not require GHCR credentials.
- Support `./scripts/release-deploy.sh --bootstrap v0.1.0` and `./scripts/db-migrate.sh --bootstrap`.
- Pull both release images and resolve SHA-256 digests before backup, validation, migration, or application start.
- Require clean `HEAD` at the release tag by default. The explicit fallback must verify the published migration bundle checksum, inventory, and contents against local migrations.
- Write backups through temporary files, validate gzip output, set mode 0600, publish archive and checksum together, and remove partial output on failure.
- Require exact HTTP status 200 for backend and frontend checks.
- Require the rollback acknowledgement before Docker image operations and log it.

### Verification contract

Run all of the following before committing:

```bash
node --test scripts/tests/release-scripts.test.mjs
node --test scripts/tests/release-integration.test.mjs
bash -n scripts/lib/release.sh
bash -n scripts/db-validate.sh
bash -n scripts/db-migrate.sh
bash -n scripts/db-backup.sh
bash -n scripts/release-deploy.sh
bash -n scripts/release-rollback.sh
ruby -e 'require "yaml"; YAML.load_file(".github/workflows/ci.yml")'
ruby -e 'require "yaml"; YAML.load_file(".github/workflows/release.yml")'
docker compose -p meridian-production -f docker-compose.prod.yml --env-file .env.example config --quiet
docker compose -p meridian-production -f docker-compose.prod.yml -f docker-compose.migration.yml --env-file .env.example config --quiet
MERIDIAN_BACKEND_IMAGE=ghcr.io/yuyidi/meridian-backend:v0.1.0 \
MERIDIAN_FRONTEND_IMAGE=ghcr.io/yuyidi/meridian-frontend:v0.1.0 \
docker compose -p meridian-production -f docker-compose.prod.yml -f docker-compose.release.yml --env-file .env.example config --quiet
cd backend && ./mvnw verify
cd ../frontend && pnpm lint && pnpm test && pnpm typecheck && pnpm build
```

Expected: every command exits zero. The real MySQL test must prove first-run bootstrap, post-migration validation, schema presence, nonempty valid backup, checksum validity, and cleanup of its temporary Compose project and volume.

### Final review checklist

- [ ] Every Important finding has a test or executable integration proof.
- [ ] Database scripts work with empty application image variables.
- [ ] Base, database, and application Compose paths resolve one project and one MySQL volume.
- [ ] Fresh-database bootstrap is reachable through the documented first-deployment command.
- [ ] Real MySQL/Flyway integration runs locally and in CI where Docker is available.
- [ ] Release workflow permissions are job-scoped and actions are pinned to full commit SHAs.
- [ ] Rollback fails without acknowledgement and succeeds with it.
- [ ] No database password is printed or logged.
- [ ] No migration is automatically reversed and no backup is automatically restored.
- [ ] Full backend and frontend verification passes.
- [ ] The fix wave is committed without pushing or creating a tag.
