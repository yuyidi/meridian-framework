# Meridian Release Runbook

## Prerequisites

- Docker Engine and Docker Compose v2 are running.
- Git is installed.
- `.env.production` exists and is not committed.
- Required values are set in `.env.production`.
- The release images are published to GHCR.
- Routine deployment runs from a clean checkout whose `HEAD` is the exact release tag.

`.env.example` sets `MERIDIAN_REFRESH_COOKIE_SECURE=false` for local HTTP verification. A production `.env.production` file must override it with `true`.

`MYSQL_HOST` and `MYSQL_PORT` are for accessing a local development database from the host. Release database scripts connect through the shared Compose network at `mysql:3306`; they do not construct a standalone host/port JDBC URL.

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
node --test scripts/tests/release-integration.test.mjs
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
ruby -e 'require "yaml"; YAML.load_file(".github/workflows/ci.yml")'
ruby -e 'require "yaml"; YAML.load_file(".github/workflows/release.yml")'
docker compose -p meridian-production -f docker-compose.prod.yml --env-file .env.example config --quiet
docker compose -p meridian-production -f docker-compose.prod.yml -f docker-compose.migration.yml --env-file .env.example config --quiet
MERIDIAN_BACKEND_IMAGE=ghcr.io/yuyidi/meridian-backend:v0.1.0 \
MERIDIAN_FRONTEND_IMAGE=ghcr.io/yuyidi/meridian-frontend:v0.1.0 \
docker compose -p meridian-production -f docker-compose.prod.yml -f docker-compose.release.yml --env-file .env.example config --quiet
```

The real MySQL integration test creates an isolated Compose project, bootstraps a fresh database, validates it, creates and verifies a backup, and removes its temporary volume. It does not require GHCR credentials.

## Publish a release

Push a semantic-version tag. GitHub Actions will:

1. Verify backend and frontend with job-scoped read access.
2. Build and push backend and frontend images with job-scoped GHCR write access.
3. Tag images with the release version and commit SHA.
4. Retag the exact verified release-version images as `latest`; it does not rebuild them.
5. Create a GitHub Release with job-scoped content write access.
6. Attach the migration bundle and SHA-256 checksum.

All workflow actions are pinned to full commit SHAs. Checkouts do not persist credentials.

## First deployment

Prepare `.env.production`, check out the exact release tag with a clean working tree, and run:

```bash
./scripts/release-deploy.sh --bootstrap v0.1.0
```

Bootstrap mode performs the normal image and source preflight, creates the backup, skips only pre-migration Flyway validation, applies migrations, and validates after migration. It is intended for a fresh MySQL database where the Flyway history table does not yet exist.

## Deploy a release

From a clean checkout at the release tag:

```bash
./scripts/release-deploy.sh v0.1.0
```

The script:

1. Validates the version and environment.
2. Verifies a clean checkout at the exact release tag, or verifies a supplied migration bundle and checksum when the clean-tag check is explicitly skipped.
3. Pulls and verifies both release images before database mutation.
4. Resolves each image to an immutable SHA-256 digest and deploys that digest.
5. Validates the release Compose configuration.
6. Starts MySQL.
7. Creates a database backup unless `MERIDIAN_SKIP_BACKUP=true`.
8. Validates migrations.
9. Applies migrations and validates again.
10. Starts backend and frontend.
11. Requires HTTP status `200` from backend health.
12. Requires HTTP status `200` from the frontend unless `MERIDIAN_SKIP_FRONTEND_CHECK=true`.

The clean-tag fallback is for exceptional deployment workflows. Set `MERIDIAN_SKIP_CLEAN_TAG_CHECK=true`, `MERIDIAN_MIGRATION_BUNDLE=<release-asset.tar.gz>`, and `MERIDIAN_MIGRATION_CHECKSUM=<release-asset.tar.gz.sha256>`. The bundle checksum, file inventory, and file contents must match the local migration directory.

## Compose project identity

`MERIDIAN_COMPOSE_PROJECT_NAME` defaults to `meridian-production`. Database and application Compose paths both use this project name, so they address the same `meridian-mysql-prod-data` volume. Do not change only one path's project name.

## Validate or migrate manually

```bash
./scripts/db-validate.sh
./scripts/db-migrate.sh
./scripts/db-migrate.sh --bootstrap
```

These scripts use `docker-compose.prod.yml` plus `docker-compose.migration.yml`. They do not require `MERIDIAN_BACKEND_IMAGE` or `MERIDIAN_FRONTEND_IMAGE`.

## Create a database backup

```bash
./scripts/db-backup.sh
```

The archive and checksum are written to `MERIDIAN_BACKUP_DIR`, defaulting to `backups/`. Both files are mode `0600`, are built through temporary files, and become visible only after the archive, gzip integrity check, and checksum succeed. A failed backup removes partial output.

## Roll back application images

After confirming the previous release's schema compatibility, run:

```bash
MERIDIAN_CONFIRM_SCHEMA_COMPATIBLE=true \
  ./scripts/release-rollback.sh v0.1.0
```

The script fails before pulling or starting images unless `MERIDIAN_CONFIRM_SCHEMA_COMPATIBLE` is exactly `true`. It logs the operator acknowledgement, resolves immutable image digests, and does not modify database schema or Flyway history.

## Database rollback decision matrix

| Situation | Safe action |
| --- | --- |
| No migration was applied | Acknowledge compatibility and run `release-rollback.sh` with the previous release. |
| Migration is backward compatible | Confirm compatibility, set `MERIDIAN_CONFIRM_SCHEMA_COMPATIBLE=true`, and run `release-rollback.sh`. |
| Migration is not backward compatible | Choose a forward fix or explicitly restore the pre-migration backup. |
| Data written after migration must be retained | Prefer a forward fix. |

## Explicit backup restore

Restore is intentionally manual. Stop application writes, verify the backup checksum, restore the database with MySQL tooling, and then deploy a compatible application image. The release scripts never automatically restore a database.

## Troubleshooting

- `Docker daemon is unavailable`: start Docker and retry.
- Clean checkout failure: check out the release tag and remove or commit local changes.
- Image preflight failure: verify the release tag and GHCR image availability before touching the database.
- Compose validation fails: verify the application image variables and `.env.production`.
- Compose project mismatch: use the same `MERIDIAN_COMPOSE_PROJECT_NAME` for database and application operations.
- Flyway validation fails: do not deploy; inspect `flyway_schema_history`.
- Fresh database validation fails before migrations: use the documented `--bootstrap` deployment path.
- Backend or frontend health fails: require HTTP `200`, then inspect backend or Nginx logs.
- GHCR pull fails: verify image tag and registry credentials.
