import test from 'node:test';
import assert from 'node:assert/strict';
import {spawnSync} from 'node:child_process';
import {chmodSync, existsSync, readdirSync, readFileSync, statSync, mkdtempSync, writeFileSync} from 'node:fs';
import {tmpdir} from 'node:os';
import {join} from 'node:path';

const root = join(import.meta.dirname, '..', '..');

function runBash(script, env = {}) {
  return spawnSync('bash', ['-c', script], {
    cwd: root,
    encoding: 'utf8',
    env: {...process.env, ...env},
  });
}

function runScript(path, args, env = {}) {
  return spawnSync(path, args, {
    cwd: root,
    encoding: 'utf8',
    env: {
      ...process.env,
      MERIDIAN_HTTP_ATTEMPTS: process.env.MERIDIAN_HTTP_ATTEMPTS || '1',
      MERIDIAN_HTTP_INTERVAL_SECONDS: process.env.MERIDIAN_HTTP_INTERVAL_SECONDS || '0',
      ...env,
    },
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

test('release checkout permits an untracked production environment file only', () => {
  const ignored = runBash('git check-ignore -q .env.production');
  assert.equal(ignored.status, 0, ignored.stderr);

  const clean = createFakeGit();
  const cleanResult = runBash(
    'source scripts/lib/release.sh; verify_release_checkout v0.1.0',
    {GIT: join(clean.dir, 'git')},
  );
  assert.equal(cleanResult.status, 0, cleanResult.stderr);
  assert.match(cleanResult.stdout, /Verified clean checkout at release tag v0\.1\.0/);

  const allowed = createFakeGit({statusOutput: '?? .env.production'});
  const allowedResult = runBash(
    'source scripts/lib/release.sh; verify_release_checkout v0.1.0',
    {GIT: join(allowed.dir, 'git')},
  );
  assert.equal(allowedResult.status, 0, allowedResult.stderr);
  assert.match(allowedResult.stdout, /Verified clean checkout at release tag v0\.1\.0/);

  const denied = createFakeGit({statusOutput: '?? .env.production\n?? unexpected-file'});
  const deniedResult = runBash(
    'source scripts/lib/release.sh; verify_release_checkout v0.1.0',
    {GIT: join(denied.dir, 'git')},
  );
  assert.equal(deniedResult.status, 1);
  assert.match(deniedResult.stderr, /Working tree is not clean/);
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

function createFakeDocker({
  output = '',
  code = 0,
  flywayCode = 0,
  dumpCode = 0,
  pullCode = 0,
} = {}) {
  const dir = mkdtempSync(join(tmpdir(), 'meridian-docker-'));
  const log = join(dir, 'docker.log');
  createExecutable(dir, 'docker', `
    if [[ "\${1:-}" == "image" && "\${3:-}" == "--format" ]]; then
      case "\$*" in
        *meridian-backend*) echo 'ghcr.io/yuyidi/meridian-backend@sha256:bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb' ;;
        *) echo 'ghcr.io/yuyidi/meridian-frontend@sha256:ffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffff' ;;
      esac
      printf '%s\\n' "\$*" >> '${log}'
      exit 0
    fi
    if [[ "\${1:-}" == "pull" && ${pullCode} -ne 0 ]]; then
      printf '%s\\n' "\$*" >> '${log}'
      exit ${pullCode}
    fi
    if [[ "\$*" == *"run --rm --no-deps flyway"* && ${flywayCode} -ne 0 ]]; then
      printf '%s\\n' "\$*" >> '${log}'
      exit ${flywayCode}
    fi
    if [[ "\$*" == *"exec -T mysql sh -c"* && ${dumpCode} -ne 0 ]]; then
      printf '%s\\n' "\$*" >> '${log}'
      exit ${dumpCode}
    fi
    if [[ "\${1:-}" == "compose" ]]; then
      printf 'compose MERIDIAN_BACKEND_IMAGE=%s MERIDIAN_FRONTEND_IMAGE=%s\\n' \\
        "\${MERIDIAN_BACKEND_IMAGE:-}" "\${MERIDIAN_FRONTEND_IMAGE:-}" >> '${log}'
    fi
    printf '%s\\n' "\$*" >> '${log}'
    ${output ? `printf '%s\\n' '${output}'` : ''}
    exit ${code}
  `);
  return {dir, log};
}

function createFakeGit({commit = 'a'.repeat(40), tagCommit = commit, dirty = false, statusOutput} = {}) {
  const dir = mkdtempSync(join(tmpdir(), 'meridian-git-'));
  const log = join(dir, 'git.log');
  const gitStatus = statusOutput ?? (dirty ? ' M local-change' : '');
  createExecutable(dir, 'git', `
    printf '%s\\n' "\$*" >> '${log}'
    case "\$*" in
      'rev-parse --verify refs/tags/v0.1.0^{commit}') echo '${tagCommit}' ;;
      'status --porcelain') printf '%s\\n' '${gitStatus}' ;;
      'rev-parse HEAD') echo '${commit}' ;;
      *) exit 2 ;;
    esac
  `);
  return {dir, log};
}

function createEnvFile() {
  const dir = mkdtempSync(join(tmpdir(), 'meridian-env-'));
  const file = join(dir, '.env.production');
  const backupDir = mkdtempSync(join(tmpdir(), 'meridian-backup-'));
  writeFileSync(file, [
    'MYSQL_DATABASE=meridian_framework',
    'MYSQL_USER=meridian',
    'MYSQL_PASSWORD=secret-value',
    'MERIDIAN_REGISTRY=ghcr.io/yuyidi',
    'MERIDIAN_BACKEND_IMAGE_NAME=meridian-backend',
    'MERIDIAN_FRONTEND_IMAGE_NAME=meridian-frontend',
    'MERIDIAN_BACKEND_IMAGE=',
    'MERIDIAN_FRONTEND_IMAGE=',
    'MERIDIAN_BACKEND_HEALTH_URL=http://fake-backend-health',
    'MERIDIAN_FRONTEND_URL=http://fake-frontend',
  ].join('\n') + '\n');
  return file;
}

test('database scripts use the application-image-independent Compose path', () => {
  const envFile = createEnvFile();
  for (const script of ['db-validate.sh', 'db-migrate.sh', 'db-backup.sh']) {
    const fake = createFakeDocker();
    const result = runScript(`scripts/${script}`, [], {
      PATH: `${fake.dir}:${process.env.PATH}`,
      MERIDIAN_ENV_FILE: envFile,
      MERIDIAN_BACKUP_DIR: mkdtempSync(join(tmpdir(), 'meridian-backup-')),
    });

    assert.equal(result.status, 0, `${script}: ${result.stderr}`);
    const commands = readFileSync(fake.log, 'utf8');
    assert.match(commands, /docker-compose\.migration\.yml/, `${script} used ${commands}`);
    assert.doesNotMatch(commands, /docker-compose\.release\.yml/, `${script} used ${commands}`);
  }
});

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

test('db-migrate --bootstrap skips only pre-migration validation', () => {
  const envFile = createEnvFile();
  const fake = createFakeDocker();
  const result = runScript('scripts/db-migrate.sh', ['--bootstrap'], {
    PATH: `${fake.dir}:${process.env.PATH}`,
    MERIDIAN_ENV_FILE: envFile,
  });

  assert.equal(result.status, 0, result.stderr);
  assert.match(result.stdout, /Bootstrap mode: skipping pre-migration validation/);
  const commands = readFileSync(fake.log, 'utf8');
  const flywayCalls = commands.split('\n').filter(line => line.includes(' flyway '));
  assert.equal(flywayCalls.length, 2);
  assert.match(flywayCalls[0], / flyway migrate$/);
  assert.match(flywayCalls[1], / flyway validate$/);
});

test('db-migrate rejects unknown arguments', () => {
  const envFile = createEnvFile();
  const fake = createFakeDocker();
  const result = runScript('scripts/db-migrate.sh', ['--unknown'], {
    PATH: `${fake.dir}:${process.env.PATH}`,
    MERIDIAN_ENV_FILE: envFile,
  });

  assert.equal(result.status, 1);
  assert.match(result.stderr, /Unknown db-migrate option/);
  assert.equal(existsSync(fake.log), false);
});

test('database scripts honor DOCKER command overrides', () => {
  const envFile = createEnvFile();
  const fake = createFakeDocker();
  const result = runScript('scripts/db-validate.sh', [], {
    PATH: '/usr/bin:/bin',
    DOCKER: join(fake.dir, 'docker'),
    MERIDIAN_ENV_FILE: envFile,
  });

  assert.equal(result.status, 0, result.stderr);
  assert.match(readFileSync(fake.log, 'utf8'), /run --rm --no-deps flyway validate/);
});

test('unexpected command failures preserve status and add context', () => {
  const envFile = createEnvFile();
  const fake = createFakeDocker({flywayCode: 42});
  const result = runScript('scripts/db-validate.sh', [], {
    PATH: `${fake.dir}:${process.env.PATH}`,
    MERIDIAN_ENV_FILE: envFile,
  });

  assert.equal(result.status, 42, result.stderr);
  assert.match(result.stderr, /Unexpected command failure \(exit 42\)/);
});

test('db-backup writes permission-restricted gzip output and checksum atomically', () => {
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
  const archive = files.find(file => file.endsWith('.sql.gz'));
  const checksum = files.find(file => file.endsWith('.sql.gz.sha256'));
  assert.ok(archive, files.join(', '));
  assert.ok(checksum, files.join(', '));
  assert.equal(statSync(join(backupDir, archive)).mode & 0o777, 0o600);
  assert.equal(statSync(join(backupDir, checksum)).mode & 0o777, 0o600);
  assert.match(result.stdout, /Database backup written/);
});

test('db-backup leaves no partial archive or checksum after failure', () => {
  const envFile = createEnvFile();
  const fake = createFakeDocker({output: '-- partial dump --', dumpCode: 13});
  const backupDir = mkdtempSync(join(tmpdir(), 'meridian-backup-'));
  const result = runScript('scripts/db-backup.sh', [], {
    PATH: `${fake.dir}:${process.env.PATH}`,
    MERIDIAN_ENV_FILE: envFile,
    MERIDIAN_BACKUP_DIR: backupDir,
  });

  assert.equal(result.status, 13, result.stderr);
  assert.deepEqual(readdirSync(backupDir), []);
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

function createFakeCurl({httpCode = 200, exitCode = 0} = {}) {
  const dir = mkdtempSync(join(tmpdir(), 'meridian-curl-'));
  createExecutable(dir, 'curl', `printf '%s\\n' '${httpCode}'; exit ${exitCode}`);
  return {dir, curl: join(dir, 'curl')};
}

function createFullFakeCommandEnvironment() {
  const docker = createFakeDocker();
  const git = createFakeGit();
  const curl = createFakeCurl();
  const envFile = createEnvFile();
  return {
    env: {
      PATH: `${docker.dir}:${curl.dir}:${process.env.PATH}`,
      DOCKER: join(docker.dir, 'docker'),
      GIT: join(git.dir, 'git'),
      CURL: curl.curl,
      MERIDIAN_ENV_FILE: envFile,
      MERIDIAN_HTTP_ATTEMPTS: '1',
      MERIDIAN_HTTP_INTERVAL_SECONDS: '0',
    },
    docker,
    git,
  };
}

test('release deploy preflights checkout and images before database mutation', () => {
  const fake = createFullFakeCommandEnvironment();
  const result = runScript('scripts/release-deploy.sh', ['v0.1.0'], fake.env);

  assert.equal(result.status, 0, result.stderr);
  assert.ok(existsSync(fake.git.log), 'release-deploy did not verify Git state');
  const commands = readFileSync(fake.docker.log, 'utf8');
  const imagePullIndex = commands.indexOf('pull ghcr.io/yuyidi/meridian-backend:v0.1.0');
  const digestIndex = commands.indexOf('image inspect --format');
  const backupIndex = commands.indexOf('exec -T mysql sh -c');
  const firstFlywayIndex = commands.indexOf('run --rm --no-deps flyway validate');
  const upIndex = commands.indexOf('up -d backend frontend');
  assert.ok(imagePullIndex >= 0, commands);
  assert.ok(digestIndex >= 0 && digestIndex < backupIndex, commands);
  assert.ok(backupIndex > imagePullIndex, commands);
  assert.ok(firstFlywayIndex > backupIndex, commands);
  assert.ok(upIndex > firstFlywayIndex, commands);
  assert.match(result.stdout, /Deployed Meridian v0.1.0/);
});

test('release deploy deploys immutable image digests', () => {
  const fake = createFullFakeCommandEnvironment();
  const result = runScript('scripts/release-deploy.sh', ['v0.1.0'], fake.env);

  assert.equal(result.status, 0, result.stderr);
  const commands = readFileSync(fake.docker.log, 'utf8');
  assert.match(commands, /MERIDIAN_BACKEND_IMAGE=ghcr\.io\/yuyidi\/meridian-backend@sha256:bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb/);
  assert.match(commands, /MERIDIAN_FRONTEND_IMAGE=ghcr\.io\/yuyidi\/meridian-frontend@sha256:ffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffff/);
  assert.match(result.stdout, /Backend image: .*@sha256:bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb/);
  assert.match(result.stdout, /Frontend image: .*@sha256:ffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffff/);
});

test('release deploy rejects a dirty release checkout before mutation', () => {
  const docker = createFakeDocker();
  const git = createFakeGit({dirty: true});
  const curl = createFakeCurl();
  const envFile = createEnvFile();
  const result = runScript('scripts/release-deploy.sh', ['v0.1.0'], {
    PATH: `${docker.dir}:${process.env.PATH}`,
    DOCKER: join(docker.dir, 'docker'),
    GIT: join(git.dir, 'git'),
    CURL: curl.curl,
    MERIDIAN_ENV_FILE: envFile,
  });

  assert.equal(result.status, 1);
  assert.match(result.stderr, /Working tree is not clean/);
  const commands = existsSync(docker.log) ? readFileSync(docker.log, 'utf8') : '';
  assert.doesNotMatch(commands, /exec -T mysql| flyway /);
});

test('release deploy rejects a checkout that does not match the release tag', () => {
  const docker = createFakeDocker();
  const git = createFakeGit({tagCommit: 'b'.repeat(40)});
  const curl = createFakeCurl();
  const envFile = createEnvFile();
  const result = runScript('scripts/release-deploy.sh', ['v0.1.0'], {
    PATH: `${docker.dir}:${process.env.PATH}`,
    DOCKER: join(docker.dir, 'docker'),
    GIT: join(git.dir, 'git'),
    CURL: curl.curl,
    MERIDIAN_ENV_FILE: envFile,
  });

  assert.equal(result.status, 1);
  assert.match(result.stderr, /HEAD does not match release tag/);
  assert.equal(existsSync(docker.log), false);
});

test('release deploy rejects failed image preflight before database mutation', () => {
  const docker = createFakeDocker({pullCode: 21});
  const git = createFakeGit();
  const curl = createFakeCurl();
  const envFile = createEnvFile();
  const result = runScript('scripts/release-deploy.sh', ['v0.1.0'], {
    PATH: `${docker.dir}:${process.env.PATH}`,
    DOCKER: join(docker.dir, 'docker'),
    GIT: join(git.dir, 'git'),
    CURL: curl.curl,
    MERIDIAN_ENV_FILE: envFile,
  });

  assert.equal(result.status, 21, result.stderr);
  const commands = existsSync(docker.log) ? readFileSync(docker.log, 'utf8') : '';
  assert.doesNotMatch(commands, /exec -T mysql| flyway /);
});

test('clean-tag check fallback requires a migration bundle and checksum', () => {
  const docker = createFakeDocker();
  const git = createFakeGit();
  const curl = createFakeCurl();
  const envFile = createEnvFile();
  const result = runScript('scripts/release-deploy.sh', ['v0.1.0'], {
    PATH: `${docker.dir}:${process.env.PATH}`,
    DOCKER: join(docker.dir, 'docker'),
    GIT: join(git.dir, 'git'),
    CURL: curl.curl,
    MERIDIAN_ENV_FILE: envFile,
    MERIDIAN_SKIP_CLEAN_TAG_CHECK: 'true',
  });

  assert.equal(result.status, 1);
  assert.match(result.stderr, /MERIDIAN_MIGRATION_BUNDLE is required/);
  const commands = existsSync(docker.log) ? readFileSync(docker.log, 'utf8') : '';
  assert.doesNotMatch(commands, /exec -T mysql| flyway /);
});

test('clean-tag check fallback rejects a checksum mismatch before mutation', () => {
  const docker = createFakeDocker();
  const git = createFakeGit();
  const curl = createFakeCurl();
  const envFile = createEnvFile();
  const assetDir = mkdtempSync(join(tmpdir(), 'meridian-bundle-'));
  const bundle = join(assetDir, 'migrations.tar.gz');
  const checksum = join(assetDir, 'migrations.tar.gz.sha256');
  spawnSync('tar', ['-czf', bundle, '-C', 'backend/meridian-server/src/main/resources/db/migration', '.'], {cwd: root});
  writeFileSync(checksum, `${'0'.repeat(64)}  migrations.tar.gz\n`);
  const result = runScript('scripts/release-deploy.sh', ['v0.1.0'], {
    PATH: `${docker.dir}:${process.env.PATH}`,
    DOCKER: join(docker.dir, 'docker'),
    GIT: join(git.dir, 'git'),
    CURL: curl.curl,
    MERIDIAN_ENV_FILE: envFile,
    MERIDIAN_SKIP_CLEAN_TAG_CHECK: 'true',
    MERIDIAN_MIGRATION_BUNDLE: bundle,
    MERIDIAN_MIGRATION_CHECKSUM: checksum,
  });

  assert.equal(result.status, 1);
  assert.match(result.stderr, /Migration bundle checksum does not match/);
  assert.equal(existsSync(docker.log), false);
});

test('clean-tag check fallback verifies the supplied migration bundle checksum', () => {
  const docker = createFakeDocker();
  const git = createFakeGit();
  const curl = createFakeCurl();
  const envFile = createEnvFile();
  const assetDir = mkdtempSync(join(tmpdir(), 'meridian-bundle-'));
  const bundle = join(assetDir, 'migrations.tar.gz');
  spawnSync('tar', ['-czf', bundle, '-C', 'backend/meridian-server/src/main/resources/db/migration', '.'], {cwd: root});
  const checksum = spawnSync('sh', ['-c', `shasum -a 256 ${JSON.stringify(bundle)} > ${JSON.stringify(bundle + '.sha256')}`], {cwd: root});
  assert.equal(checksum.status, 0, checksum.stderr);
  const result = runScript('scripts/release-deploy.sh', ['v0.1.0'], {
    PATH: `${docker.dir}:${process.env.PATH}`,
    DOCKER: join(docker.dir, 'docker'),
    GIT: join(git.dir, 'git'),
    CURL: curl.curl,
    MERIDIAN_ENV_FILE: envFile,
    MERIDIAN_SKIP_CLEAN_TAG_CHECK: 'true',
    MERIDIAN_MIGRATION_BUNDLE: bundle,
    MERIDIAN_MIGRATION_CHECKSUM: bundle + '.sha256',
  });

  assert.equal(result.status, 0, result.stderr);
  assert.match(result.stdout, /Verified published migration bundle checksum/);
  assert.match(readFileSync(docker.log, 'utf8'), /up -d backend frontend/);
});

test('release deploy --bootstrap skips only pre-migration validation after preflight', () => {
  const fake = createFullFakeCommandEnvironment();
  const result = runScript('scripts/release-deploy.sh', ['--bootstrap', 'v0.1.0'], fake.env);

  assert.equal(result.status, 0, result.stderr);
  const commands = readFileSync(fake.docker.log, 'utf8');
  const backupIndex = commands.indexOf('exec -T mysql sh -c');
  const migrateIndex = commands.indexOf('run --rm --no-deps flyway migrate');
  const validateCalls = commands.split('\n').filter(line => line.includes('run --rm --no-deps flyway validate'));
  assert.ok(backupIndex >= 0, commands);
  assert.ok(migrateIndex > backupIndex, commands);
  assert.equal(validateCalls.length, 1, commands);
  assert.match(result.stdout, /Bootstrap mode: skipping pre-migration validation/);
});

test('release deploy rejects an invalid version', () => {
  const fake = createFullFakeCommandEnvironment();
  const result = runScript('scripts/release-deploy.sh', ['0.1.0'], fake.env);

  assert.equal(result.status, 1);
  assert.match(result.stderr, /Release version must match/);
});

test('wait_for_http accepts only HTTP 200', () => {
  for (const httpCode of [201, 204, 301, 404, 500]) {
    const curl = createFakeCurl({httpCode});
    const result = runBash(
      'source scripts/lib/release.sh; MERIDIAN_HTTP_ATTEMPTS=1 MERIDIAN_HTTP_INTERVAL_SECONDS=0 wait_for_http http://example.test label',
      {PATH: `${join(curl.dir)}:${process.env.PATH}`, CURL: curl.curl},
    );

    assert.equal(result.status, 1, `HTTP ${httpCode}: ${result.stderr}`);
    assert.match(result.stderr, /did not become available/);
  }
});

test('wait_for_http accepts HTTP 200', () => {
  const curl = createFakeCurl({httpCode: 200});
  const result = runBash(
    'source scripts/lib/release.sh; wait_for_http http://example.test label',
    {PATH: `${join(curl.dir)}:${process.env.PATH}`, CURL: curl.curl},
  );

  assert.equal(result.status, 0, result.stderr);
  assert.match(result.stdout, /label is available/);
});

test('release rollback requires an explicit schema compatibility acknowledgement', () => {
  const fake = createFullFakeCommandEnvironment();
  const result = runScript('scripts/release-rollback.sh', ['v0.1.0'], fake.env);

  assert.equal(result.status, 1);
  assert.match(result.stderr, /MERIDIAN_CONFIRM_SCHEMA_COMPATIBLE=true/);
  assert.equal(existsSync(fake.docker.log), false);
});

test('release rollback deploys after explicit schema compatibility acknowledgement', () => {
  const fake = createFullFakeCommandEnvironment();
  const result = runScript('scripts/release-rollback.sh', ['v0.1.0'], {
    ...fake.env,
    MERIDIAN_CONFIRM_SCHEMA_COMPATIBLE: 'true',
  });

  assert.equal(result.status, 0, result.stderr);
  assert.match(result.stdout, /Schema compatibility acknowledged by operator/);
  const commands = readFileSync(fake.docker.log, 'utf8');
  assert.doesNotMatch(commands, / flyway /);
  assert.match(commands, /up -d backend frontend/);
  assert.match(result.stdout, /Rolled back application images to v0.1.0/);
});

test('release rollback rejects an invalid version', () => {
  const fake = createFullFakeCommandEnvironment();
  const result = runScript('scripts/release-rollback.sh', ['latest'], fake.env);

  assert.equal(result.status, 1);
  assert.match(result.stderr, /Release version must match/);
});

function composeConfig(files, env = {}) {
  return spawnSync('docker', [
    'compose',
    '-p',
    'meridian-production',
    ...files.flatMap(file => ['-f', file]),
    '--env-file',
    '.env.example',
    'config',
    '--format',
    'json',
  ], {cwd: root, encoding: 'utf8', env: {...process.env, ...env}});
}

test('base, database, and release paths resolve the same Compose project and volume', () => {
  const imageEnv = {
    MERIDIAN_BACKEND_IMAGE: 'ghcr.io/yuyidi/meridian-backend:v0.1.0',
    MERIDIAN_FRONTEND_IMAGE: 'ghcr.io/yuyidi/meridian-frontend:v0.1.0',
  };
  const configs = [
    composeConfig(['docker-compose.prod.yml']),
    composeConfig(['docker-compose.prod.yml', 'docker-compose.migration.yml'], {MERIDIAN_BACKEND_IMAGE: '', MERIDIAN_FRONTEND_IMAGE: ''}),
    composeConfig(['docker-compose.prod.yml', 'docker-compose.release.yml'], imageEnv),
  ].map(result => {
    assert.equal(result.status, 0, result.stderr);
    return JSON.parse(result.stdout);
  });

  assert.equal(configs[0].name, 'meridian-production');
  assert.equal(configs[1].name, 'meridian-production');
  assert.equal(configs[2].name, 'meridian-production');
  const volumeName = 'meridian-production_meridian-mysql-prod-data';
  assert.equal(configs[0].volumes['meridian-mysql-prod-data'].name, volumeName);
  assert.equal(configs[1].volumes['meridian-mysql-prod-data'].name, volumeName);
  assert.equal(configs[2].volumes['meridian-mysql-prod-data'].name, volumeName);
});

test('migration Compose path is independent of application images', () => {
  const overlay = readFileSync('docker-compose.migration.yml', 'utf8');
  const result = composeConfig(
    ['docker-compose.prod.yml', 'docker-compose.migration.yml'],
    {MERIDIAN_BACKEND_IMAGE: '', MERIDIAN_FRONTEND_IMAGE: ''},
  );

  assert.equal(result.status, 0, result.stderr);
  assert.ok(overlay.includes('image: flyway/flyway:12.4.0-alpine'));
  assert.ok(overlay.includes('profiles:'));
  assert.ok(overlay.includes('- tools'));
  assert.ok(overlay.includes('jdbc:mysql://mysql:3306/${MYSQL_DATABASE:?MYSQL_DATABASE is required}'));
  assert.ok(overlay.includes('./backend/meridian-server/src/main/resources/db/migration:/flyway/sql:ro'));
  assert.doesNotMatch(overlay, /MERIDIAN_(BACKEND|FRONTEND)_IMAGE/);
});

test('release overlay resets image services to exact image references without changing project identity', () => {
  const overlay = readFileSync('docker-compose.release.yml', 'utf8');

  assert.doesNotMatch(overlay, /^name:/);
  assert.ok(overlay.includes('  backend:\n    build: !reset null\n    image: ${MERIDIAN_BACKEND_IMAGE:?MERIDIAN_BACKEND_IMAGE is required}'));
  assert.ok(overlay.includes('  frontend:\n    build: !reset null\n    image: ${MERIDIAN_FRONTEND_IMAGE:?MERIDIAN_FRONTEND_IMAGE is required}'));
  assert.doesNotMatch(overlay, /flyway/);
});

function parseYaml(file) {
  const result = spawnSync('ruby', [
    '-rjson',
    '-ryaml',
    '-e',
    `puts YAML.safe_load(File.read(${JSON.stringify(file)}), aliases: true).to_json`,
  ], {cwd: root, encoding: 'utf8'});
  assert.equal(result.status, 0, result.stderr);
  return JSON.parse(result.stdout);
}

test('release workflow is syntactically valid YAML', () => {
  parseYaml('.github/workflows/release.yml');
});

test('release workflow uses job-scoped least privilege', () => {
  const workflow = parseYaml('.github/workflows/release.yml');

  assert.equal(workflow.permissions, undefined);
  assert.deepEqual(workflow.jobs.verify.permissions, {contents: 'read'});
  assert.deepEqual(workflow.jobs.images.permissions, {packages: 'write'});
  assert.deepEqual(workflow.jobs.latest.permissions, {packages: 'write'});
  assert.deepEqual(workflow.jobs.release.permissions, {contents: 'write'});
  for (const jobName of ['verify', 'images', 'latest', 'release']) {
    const checkout = workflow.jobs[jobName].steps.find(step => step.uses?.startsWith('actions/checkout'));
    assert.ok(checkout, `${jobName} has no checkout`);
    assert.equal(checkout.with['persist-credentials'], false, jobName);
  }
});

test('release workflow pins all external actions to full commit SHAs', () => {
  const workflow = readFileSync('.github/workflows/release.yml', 'utf8');
  const uses = [...workflow.matchAll(/uses:\s*([^@\s]+)@([^\s]+)/g)];
  assert.ok(uses.length >= 8, `Expected pinned actions, found ${uses.length}`);
  for (const [, action, revision] of uses) {
    assert.match(revision, /^[0-9a-f]{40}$/, `${action} is not pinned to a full commit SHA`);
  }
});

test('latest tags are retagged from the verified release images', () => {
  const workflow = parseYaml('.github/workflows/release.yml');
  const latest = JSON.stringify(workflow.jobs.latest.steps);
  const releaseImages = JSON.stringify(workflow.jobs.images.steps);

  assert.match(latest, /docker buildx imagetools create/);
  assert.match(latest, /meridian-backend:\$\{VERSION\}/);
  assert.match(latest, /meridian-frontend:\$\{VERSION\}/);
  assert.doesNotMatch(latest, /docker\/build-push-action/);
  assert.doesNotMatch(releaseImages, /:latest/);
});

test('CI runs the real MySQL release integration test', () => {
  const workflow = readFileSync('.github/workflows/ci.yml', 'utf8');
  assert.match(workflow, /release-integration\.test\.mjs/);
  assert.match(workflow, /persist-credentials: false/);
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
    'MERIDIAN_COMPOSE_PROJECT_NAME=',
    'MERIDIAN_CONFIRM_SCHEMA_COMPATIBLE=',
  ].forEach(required => {
    assert.ok(content.includes(required), `Missing ${required}`);
  });
});
