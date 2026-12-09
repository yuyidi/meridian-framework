# Meridian Release Runbook

## Prerequisites

- Docker Engine and Docker Compose v2 are running.
- Git is installed.
- `.env.production` exists and is not committed.
- Required values are set in `.env.production`.
- The release images are published to GHCR.

`.env.example` sets `MERIDIAN_REFRESH_COOKIE_SECURE=false` for local HTTP verification. A production `.env.production` file must override it with `true`.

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
