import test from 'node:test';
import assert from 'node:assert/strict';
import {spawnSync} from 'node:child_process';
import {mkdtempSync, readdirSync, readFileSync, statSync, writeFileSync} from 'node:fs';
import {tmpdir} from 'node:os';
import {join} from 'node:path';
import {randomBytes} from 'node:crypto';

const root = join(import.meta.dirname, '..', '..');

function run(command, args, options = {}) {
  return spawnSync(command, args, {
    cwd: root,
    encoding: 'utf8',
    ...options,
    env: {
      ...process.env,
      ...(options.env || {}),
    },
  });
}

function assertSuccess(result, label) {
  assert.equal(result.status, 0, `${label}: ${result.stderr}`);
}

test('release database scripts bootstrap, validate, and back up a fresh MySQL database', () => {
  assertSuccess(run('docker', ['info']), 'Docker daemon');

  const workDir = mkdtempSync(join(tmpdir(), 'meridian-release-integration-'));
  const backupDir = mkdtempSync(join(tmpdir(), 'meridian-release-backup-'));
  const project = `meridian-it-${process.pid}-${Date.now().toString(36)}`;
  const envFile = join(workDir, '.env.production');
  const databasePassword = randomBytes(24).toString('hex');
  const rootPassword = randomBytes(24).toString('hex');

  writeFileSync(envFile, [
    'MYSQL_DATABASE=meridian_framework',
    'MYSQL_USER=meridian',
    `MYSQL_PASSWORD=${databasePassword}`,
    `MYSQL_ROOT_PASSWORD=${rootPassword}`,
    'MERIDIAN_BACKEND_IMAGE=',
    'MERIDIAN_FRONTEND_IMAGE=',
    `MERIDIAN_COMPOSE_PROJECT_NAME=${project}`,
    `MERIDIAN_BACKUP_DIR=${backupDir}`,
    `MERIDIAN_PROD_COMPOSE_FILE=${join(root, 'docker-compose.prod.yml')}`,
    `MERIDIAN_MIGRATION_COMPOSE_FILE=${join(root, 'docker-compose.migration.yml')}`,
    `MERIDIAN_RELEASE_COMPOSE_FILE=${join(root, 'docker-compose.release.yml')}`,
  ].join('\n') + '\n');

  const composeDatabaseArgs = [
    'compose',
    '-p',
    project,
    '-f',
    join(root, 'docker-compose.prod.yml'),
    '-f',
    join(root, 'docker-compose.migration.yml'),
    '--env-file',
    envFile,
  ];
  const scriptEnv = {
    PATH: process.env.PATH,
    MERIDIAN_ENV_FILE: envFile,
  };

  let cleanup;
  try {
    assertSuccess(
      run('./scripts/db-migrate.sh', ['--bootstrap'], {env: scriptEnv}),
      'Fresh-database bootstrap migration',
    );
    assertSuccess(
      run('./scripts/db-validate.sh', [], {env: scriptEnv}),
      'Post-bootstrap Flyway validation',
    );

    const history = run('docker', [
      ...composeDatabaseArgs,
      'exec',
      '-T',
      'mysql',
      'sh',
      '-c',
      'MYSQL_PWD="$MYSQL_PASSWORD" exec mysql --batch --skip-column-names -h127.0.0.1 -u"$MYSQL_USER" "$MYSQL_DATABASE" -e "SELECT COUNT(*) FROM flyway_schema_history; SELECT COUNT(*) FROM sys_user; SELECT COUNT(*) FROM sys_role; SELECT COUNT(*) FROM sys_menu;"',
    ]);
    assertSuccess(history, 'Schema verification');
    const counts = history.stdout.trim().split('\n').map(Number);
    assert.ok(counts[0] > 0, `Expected migration history, got ${history.stdout}`);
    assert.equal(counts.length, 4, `Expected core schema tables, got ${history.stdout}`);
    assert.ok(counts.every(Number.isFinite), `Expected numeric table counts, got ${history.stdout}`);

    assertSuccess(
      run('./scripts/db-backup.sh', [], {env: scriptEnv}),
      'Database backup',
    );
    const files = readdirSync(backupDir).sort();
    assert.equal(files.length, 2, files.join(', '));
    const archive = files.find(file => file.endsWith('.sql.gz'));
    const checksum = files.find(file => file.endsWith('.sql.gz.sha256'));
    assert.ok(archive, files.join(', '));
    assert.ok(checksum, files.join(', '));
    assert.ok(statSync(join(backupDir, archive)).size > 0, 'Backup archive is empty');
    assert.equal(statSync(join(backupDir, archive)).mode & 0o777, 0o600);
    assert.equal(statSync(join(backupDir, checksum)).mode & 0o777, 0o600);
    assertSuccess(
      run('gzip', ['-t', join(backupDir, archive)]),
      'Backup gzip integrity',
    );
    assertSuccess(
      run('sh', ['-c', `cd ${JSON.stringify(backupDir)} && shasum -a 256 -c ${JSON.stringify(checksum)}`]),
      'Backup checksum',
    );
    assert.ok(readFileSync(join(backupDir, checksum), 'utf8').includes(archive));
  } finally {
    cleanup = run('docker', [
      ...composeDatabaseArgs,
      'down',
      '--volumes',
      '--remove-orphans',
    ]);
  }

  assertSuccess(cleanup, 'Temporary Compose project cleanup');
});
