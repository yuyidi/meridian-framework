import test from 'node:test';
import assert from 'node:assert/strict';
import {spawnSync} from 'node:child_process';
import {chmodSync, readdirSync, readFileSync, mkdtempSync, writeFileSync} from 'node:fs';
import {tmpdir} from 'node:os';
import {join} from 'node:path';

const root = join(import.meta.dirname, '..', '..');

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

function createExecutable(directory, name, body) {
  const path = join(directory, name);
  writeFileSync(path, `#!/usr/bin/env bash\n${body}\n`);
  chmodSync(path, 0o755);
  return path;
}

function createFakeDocker({output = '', code = 0, inspectDigest = 'ghcr.io/example/image@sha256:fake'} = {}) {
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
  const commands = readFileSync(fake.log, 'utf8').trimEnd();
  assert.match(commands, /run --rm --no-deps flyway/);
  assert.match(commands, /--env-file .*\.env\.production/);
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
  const output = `${validate.stdout}${validate.stderr}${migrate.stdout}${migrate.stderr}${backup.stdout}${backup.stderr}`;
  assert.doesNotMatch(output, /secret-value/);
  const commands = readFileSync(fake.log, 'utf8');
  assert.doesNotMatch(commands, /secret-value/);
});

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
  const backupIndex = commands.indexOf('exec -T mysql sh -c');
  const firstFlywayIndex = commands.indexOf('run --rm --no-deps flyway validate');
  const pullIndex = commands.indexOf('pull backend frontend');
  const upIndex = commands.indexOf('up -d backend frontend');
  assert.ok(backupIndex >= 0, commands);
  assert.ok(firstFlywayIndex > backupIndex, commands);
  assert.ok(pullIndex > firstFlywayIndex, commands);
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

test('release overlay defines the profile-only Flyway database connection', () => {
  const overlay = readFileSync('docker-compose.release.yml', 'utf8');

  assert.ok(overlay.includes('image: flyway/flyway:12.4.0-alpine'));
  assert.ok(overlay.includes('profiles:'));
  assert.ok(overlay.includes('- tools'));
  assert.ok(overlay.includes('FLYWAY_URL: jdbc:mysql://mysql:3306/${MYSQL_DATABASE:?MYSQL_DATABASE is required}'));
  assert.ok(overlay.includes('FLYWAY_USER: ${MYSQL_USER:?MYSQL_USER is required}'));
  assert.ok(overlay.includes('FLYWAY_PASSWORD: ${MYSQL_PASSWORD:?MYSQL_PASSWORD is required}'));
  assert.ok(overlay.includes('./backend/meridian-server/src/main/resources/db/migration:/flyway/sql:ro'));
});

test('release overlay resets image services to exact image references', () => {
  const overlay = readFileSync('docker-compose.release.yml', 'utf8');

  assert.ok(
    overlay.includes(
      '  backend:\n    build: !reset null\n    image: ${MERIDIAN_BACKEND_IMAGE:?MERIDIAN_BACKEND_IMAGE is required}'
    ),
    overlay
  );
  assert.ok(
    overlay.includes(
      '  frontend:\n    build: !reset null\n    image: ${MERIDIAN_FRONTEND_IMAGE:?MERIDIAN_FRONTEND_IMAGE is required}'
    ),
    overlay
  );
});

test('release workflow is syntactically valid YAML', () => {
  const result = spawnSync('ruby', [
    '-e',
    'require "yaml"; YAML.load_file(".github/workflows/release.yml")',
  ], {cwd: root, encoding: 'utf8'});

  assert.equal(result.status, 0, result.stderr);
});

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
