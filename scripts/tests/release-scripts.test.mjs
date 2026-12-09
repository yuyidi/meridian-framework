import test from 'node:test';
import assert from 'node:assert/strict';
import {spawnSync} from 'node:child_process';
import {mkdtempSync, writeFileSync} from 'node:fs';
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
