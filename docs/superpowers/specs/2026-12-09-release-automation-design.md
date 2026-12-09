# Meridian Release Automation Design

## Status

- **Date:** 2026-12-09
- **Decision:** Approved by the project owner in conversation
- **Scope:** Milestone 7 — controlled release, migration, verification, and rollback
- **Target repository:** `meridian-framework`

## Problem

Meridian currently has reliable local verification and CI, but release execution is still manual. The production profile intentionally disables automatic Flyway migrations, while Docker Compose builds images from source at deployment time. The project therefore lacks an immutable release artifact strategy, an operator-controlled database migration path, post-deployment verification, and a documented application rollback procedure.

This phase turns the existing build into a repeatable release process without assuming a specific cloud provider or Kubernetes runtime.

## Goals

1. Produce versioned backend and frontend images from a Git tag.
2. Publish those images to GitHub Container Registry.
3. Generate a GitHub Release with checksums and migration assets.
4. Provide operator-controlled Flyway validation and migration scripts.
5. Provide an optional database backup script with a checksum.
6. Deploy release images through a Compose overlay instead of rebuilding source on the server.
7. Verify backend health and frontend availability after deployment.
8. Roll back application images to a prior release without automatically reversing database schema changes.
9. Keep the release process usable with Docker Compose on a server or local production-style environment.
10. Document prerequisites, execution order, failure handling, and rollback boundaries.

## Non-Goals

This phase does not introduce:

- Kubernetes, Argo CD, or cloud-provider deployment integration.
- HashiCorp Vault or another secrets-management system.
- Automatic destructive database rollback.
- Multi-environment configuration management.
- Automated TLS certificate issuance.
- Release approval workflow beyond the existing Git tag and GitHub Actions execution.
- Distribution of a standalone executable JAR through GitHub Release.

These can be layered on later after a real deployment target is selected.

## Current Release Inputs

The release process will use the following repository-owned inputs:

- Git tag matching `v*`, for example `v0.1.0`.
- Git commit SHA, shortened to 12 characters.
- Backend Docker build context: `backend/`.
- Frontend Docker build context: `frontend/`.
- Flyway migrations: `backend/meridian-server/src/main/resources/db/migration/`.
- Production Compose base file: `docker-compose.prod.yml`.
- Production environment file: `.env.production`, created from `.env.example`.

## Version and Image Strategy

A tag must use semantic-version form `vMAJOR.MINOR.PATCH`. The workflow will reject other tag names.

For a release tag `v0.1.0` at commit `d66bf47c5427`, the workflow will publish:

```text
ghcr.io/yuyidi/meridian-backend:v0.1.0
ghcr.io/yuyidi/meridian-backend:d66bf47c5427
ghcr.io/yuyidi/meridian-frontend:v0.1.0
ghcr.io/yuyidi/meridian-frontend:d66bf47c5427
```

The workflow will also publish a `latest` tag only after the complete verification job succeeds. `latest` is a convenience tag, not the deployment source of truth; deployment scripts require an explicit version.

## Release Workflow

A new workflow, `.github/workflows/release.yml`, will trigger on pushed tags matching `v*`.

Jobs:

1. **verify**
   - Check out the tag.
   - Run backend `./mvnw verify`.
   - Run frontend `pnpm install --frozen-lockfile`, `pnpm lint`, `pnpm test`, `pnpm typecheck`, and `pnpm build`.
   - Run `docker compose config --quiet` against the production-style Compose configuration.
2. **images**
   - Depend on `verify`.
   - Build backend and frontend images.
   - Log in to GHCR with the workflow-provided `GITHUB_TOKEN`.
   - Push both semantic-version and commit-SHA tags.
   - Publish `latest` only after all release tags are pushed.
3. **release**
   - Depend on `images`.
   - Create a GitHub Release for the tag.
   - Build a migration bundle from the repository migration directory.
   - Generate SHA-256 checksums for the migration bundle.
   - Attach the bundle and checksum file to the GitHub Release.
   - Use the tag name as the release title.
   - Use generated release notes from commit history.

GitHub Actions will need the built-in permission to write packages and release content:

```yaml
permissions:
  contents: write
  packages: write
```

## Migration Tooling

The runtime migration tool is the pinned Docker image:

```text
flyway/flyway:12.4.0-alpine
```

This version matches the current application dependency:

```text
org.flywaydb:flyway-core:12.4.0
```

Scripts will mount `backend/meridian-server/src/main/resources/db/migration` as read-only and will never modify migration files.

### Database URL construction

The scripts will construct a Flyway JDBC URL from `.env.production` variables:

```text
jdbc:mysql://${MYSQL_HOST}:${MYSQL_PORT}/${MYSQL_DATABASE}
```

Defaults for a Docker Compose deployment will be:

```text
MYSQL_HOST=127.0.0.1
MYSQL_PORT=3306
```

The database name, username, and password always come from the environment file.

### `scripts/db-validate.sh`

Behavior:

1. Require `.env.production`.
2. Require `MYSQL_DATABASE`, `MYSQL_USER`, and `MYSQL_PASSWORD`.
3. Require the migration directory.
4. Verify that Docker is running.
5. Run `flyway validate`.
6. Exit non-zero on failure.
7. Make no schema changes.

### `scripts/db-migrate.sh`

Behavior:

1. Require `.env.production`.
2. Require the same variables as validation.
3. Verify that Docker is running.
4. Run `flyway validate` before migration.
5. Run `flyway migrate`.
6. Run `flyway validate` again after migration.
7. Exit non-zero if any step fails.

The script will support an optional environment variable:

```text
MERIDIAN_SKIP_PREVALIDATE=true
```

This is intended only for first-run bootstrapping when no schema history table exists yet. It will not skip the post-migration validation.

### `scripts/db-backup.sh`

Behavior:

1. Require `.env.production`.
2. Require MySQL connection variables.
3. Verify that Docker is running.
4. Run `mysqldump` in the pinned `mysql:8.0` image.
5. Write a timestamped gzip archive under `backups/`.
6. Write a SHA-256 checksum alongside the archive.
7. Print both output paths.
8. Exit non-zero on failure.

The default output directory is `backups/`, configurable with:

```text
MERIDIAN_BACKUP_DIR=/absolute/or/relative/path
```

## Release Compose Overlay

A new file, `docker-compose.release.yml`, will override source-build behavior with immutable images.

The deploy command will combine:

```bash
docker compose \
  -f docker-compose.prod.yml \
  -f docker-compose.release.yml \
  --env-file .env.production \
  up -d
```

The overlay will set:

```yaml
backend:
  build: !reset null
  image: ${MERIDIAN_BACKEND_IMAGE}

frontend:
  build: !reset null
  image: ${MERIDIAN_FRONTEND_IMAGE}
```

If the installed Docker Compose version does not support `!reset null`, the overlay will use the equivalent supported form with the image key and an explicit compose configuration test. The final implementation must pass `docker compose config --quiet`.

## Deployment Script

`scripts/release-deploy.sh` will accept a required release version:

```bash
./scripts/release-deploy.sh v0.1.0
```

It will:

1. Validate that the version matches `v[0-9]+\.[0-9]+\.[0-9]+`.
2. Validate that `.env.production` exists.
3. Validate required environment variables.
4. Derive image names from `MERIDIAN_REGISTRY`, `MERIDIAN_BACKEND_IMAGE_NAME`, and `MERIDIAN_FRONTEND_IMAGE_NAME`, with GHCR defaults.
5. Validate that the backend and frontend image tags exist in the registry.
6. Validate both Compose files with `docker compose config --quiet`.
7. Verify that Docker is running.
8. Verify the MySQL service is healthy.
9. Run `scripts/db-validate.sh`.
10. Run `scripts/db-migrate.sh`.
11. Pull the exact backend and frontend release images.
12. Start the release Compose stack.
13. Wait for backend health.
14. Request `/api/health` and require HTTP 200.
15. Request the frontend root and require HTTP 200.
16. Print the deployed version, image digests, and verification results.
17. Exit non-zero on any failure.

The script will support:

```text
MERIDIAN_SKIP_BACKUP=true
MERIDIAN_SKIP_FRONTEND_CHECK=true
```

Frontend verification may be skipped only in an offline or firewalled environment. Database migration cannot be skipped.

The default backend URL will be:

```text
http://127.0.0.1:8081/api/health
```

The default frontend URL will be:

```text
http://127.0.0.1:8081/
```

Both can be overridden with:

```text
MERIDIAN_BACKEND_HEALTH_URL
MERIDIAN_FRONTEND_URL
```

## Rollback Script

`scripts/release-rollback.sh` will accept a required prior release version:

```bash
./scripts/release-rollback.sh v0.1.0
```

It will:

1. Validate the version format.
2. Validate `.env.production`.
3. Validate required environment variables.
4. Verify that Docker is running.
5. Verify that the target backend and frontend images exist.
6. Pull the target images.
7. Update `MERIDIAN_BACKEND_IMAGE` and `MERIDIAN_FRONTEND_IMAGE`.
8. Start the release Compose stack with those images.
9. Wait for backend health.
10. Verify backend and frontend HTTP responses.
11. Print the rollback result.
12. Exit non-zero on any failure.

The rollback script will never modify Flyway history and will never automatically restore a database backup.

## Database Restoration Boundary

Application rollback is automatic only at the image level. Database rollback is a separate operator decision.

If a release contains a schema or data migration, rollback must follow one of these documented paths:

1. **Forward fix:** retain the migrated database and deploy a corrected later release.
2. **Application-only rollback:** verify documentation that the previous backend is compatible with the migrated schema, then run the application rollback script.
3. **Backup restore:** stop writes, restore a pre-migration backup explicitly, and accept data loss after the backup timestamp.

A release is allowed to use the application rollback script by default only when no new migration was applied. If a migration was applied, the operator must choose one of the three paths above and record the decision.

## Environment File Contract

`.env.example` will document both deployment and release variables:

```dotenv
MYSQL_ROOT_PASSWORD=change-me
MYSQL_DATABASE=meridian_framework
MYSQL_USER=meridian
MYSQL_PASSWORD=change-me
MYSQL_HOST=127.0.0.1
MYSQL_PORT=3306
APP_SECURITY_JWT_SECRET=change-to-at-least-32-bytes
MERIDIAN_WEB_CORS_ALLOWED_ORIGINS=http://localhost:5173
MERIDIAN_WEB_CORS_ALLOW_CREDENTIALS=true
MERIDIAN_REFRESH_COOKIE_SECURE=false
MERIDIAN_REGISTRY=ghcr.io/yuyidi
MERIDIAN_BACKEND_IMAGE_NAME=meridian-backend
MERIDIAN_FRONTEND_IMAGE_NAME=meridian-frontend
MERIDIAN_BACKEND_IMAGE=
MERIDIAN_FRONTEND_IMAGE=
MERIDIAN_BACKEND_HEALTH_URL=http://127.0.0.1:8081/api/health
MERIDIAN_FRONTEND_URL=http://127.0.0.1:8081/
MERIDIAN_BACKUP_DIR=backups
```

Production values must be stored in `.env.production`, which must not be committed.

## Error Handling

Every script must:

- Use `set -euo pipefail`.
- Print a clear one-line failure message on unexpected errors.
- Preserve the underlying command's non-zero exit status where practical.
- Never print secret values.
- Never echo database passwords into logs.
- Use `docker compose` rather than legacy `docker-compose`.
- Refuse to continue if Docker is unavailable.
- Refuse to deploy without exact image names.
- Refuse to proceed after failed migration validation.

## Documentation

This phase will update:

- `docs/release.md` — end-to-end release, rollback, backup, and restore guide.
- `docs/deployment.md` — release image deployment path and prerequisites.
- `docs/known-limitations.md` — replace the open `DP-OPS-002` entry with the implemented release process and remaining boundaries.
- `.env.example` — complete release and deployment variable contract.

The release guide must include:

- Prerequisites.
- First deployment.
- Routine deployment.
- Migration validation.
- Migration execution.
- Backup.
- Release workflow.
- Image verification.
- Health checks.
- Application rollback.
- Database rollback decision matrix.
- Troubleshooting.

## Test Strategy

The implementation must include automated and executable verification:

1. `bash -n` syntax checks for all new scripts.
2. `docker compose config --quiet` for base, release, and combined configurations.
3. Workflow YAML structural checks using Ruby's standard YAML parser.
4. Shell contract tests for version and environment validation, using temporary files and mocked commands where necessary.
5. Integration execution of `db-validate.sh` and `db-migrate.sh` against a temporary MySQL container.
6. Full backend verification.
7. Full frontend lint, test, typecheck, and build.
8. Documentation review for stale release claims.

The release workflow itself cannot be fully exercised without pushing a real tag. Its first production-style execution is therefore the final acceptance step and must be performed only after all repository-level checks pass.

## Acceptance Criteria

Milestone 7 is complete when:

1. `main` is synchronized with the remote.
2. A tag matching `v*` triggers the release workflow.
3. Backend and frontend images are published with semantic-version and commit-SHA tags.
4. A GitHub Release contains migration assets and checksums.
5. `scripts/db-validate.sh` validates a real MySQL schema without modifying it.
6. `scripts/db-migrate.sh` applies pending migrations and validates afterward.
7. `scripts/db-backup.sh` creates a compressed backup and checksum.
8. `docker-compose.release.yml` deploys exact release images.
9. `scripts/release-deploy.sh` performs migration, deployment, and health verification.
10. `scripts/release-rollback.sh` restores a prior application image set.
11. Rollback documentation clearly separates application rollback from database restoration.
12. `.env.example` documents every release variable.
13. Automated script, Compose, backend, and frontend checks pass.
14. Documentation no longer marks release automation as an open operational gap.

## Open Boundaries

The following remain outside this milestone:

- Publishing the first real `v0.1.0` tag.
- Connecting the workflow to an external container registry other than GHCR.
- Real-server deployment validation.
- Automated database restore.
- Deployment to Kubernetes.
- Secret rotation and external secret storage.
- Cross-instance database migration locking beyond MySQL and Flyway's normal behavior.
