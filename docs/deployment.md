# Meridian Deployment Guide

This guide describes the production-style Docker deployment introduced in Milestone 6.

## Overview

The production stack contains:

- MySQL 8
- Spring Boot backend
- Nginx frontend

The frontend image contains only built static assets. The backend image contains only the executable Spring Boot JAR.

## Build images

From the repository root:

```bash
docker build -t meridian-backend ./backend
docker build -t meridian-frontend ./frontend
```

The backend image uses a multi-stage Maven build. The runtime image contains the Spring Boot JAR and a Java 17 runtime.

The frontend image uses a multi-stage Node build. The runtime image contains Nginx and the built Vite assets.

## Deploy a published release image

Copy `.env.example` to `.env.production`, set production values, check out the exact release tag with a clean working tree, then run:

```bash
./scripts/release-deploy.sh v0.1.0
```

For a fresh MySQL database, use the separate first-deployment command:

```bash
./scripts/release-deploy.sh --bootstrap v0.1.0
```

The application overlay, `docker-compose.release.yml`, replaces source builds with exact images derived from `MERIDIAN_REGISTRY`, the image names, and the release tag. Deployment pulls both images before database mutation, resolves their immutable SHA-256 digests, and starts those digests. Database migration runs through the database overlay, `docker-compose.migration.yml`, which does not require backend or frontend image variables.

All release paths use `MERIDIAN_COMPOSE_PROJECT_NAME` (default `meridian-production`) so database and application operations address the same MySQL volume. Production-style source builds should use the same explicit project:

```bash
docker compose -p meridian-production \
  -f docker-compose.prod.yml \
  --env-file .env.production \
  up -d --build
```

For the full release process, see [release.md](release.md).

## Production environment file

Create a production environment file before starting the stack:

```bash
cp .env.example .env.production
```

Required values:

```dotenv
MYSQL_ROOT_PASSWORD=<strong-root-password>
MYSQL_DATABASE=meridian_framework
MYSQL_USER=meridian
MYSQL_PASSWORD=<strong-database-password>
APP_SECURITY_JWT_SECRET=<at-least-32-bytes>
MERIDIAN_WEB_CORS_ALLOWED_ORIGINS=https://your-domain.example
MERIDIAN_WEB_CORS_ALLOW_CREDENTIALS=true
MERIDIAN_REFRESH_COOKIE_SECURE=true
MERIDIAN_REGISTRY=ghcr.io/yuyidi
MERIDIAN_BACKEND_IMAGE_NAME=meridian-backend
MERIDIAN_FRONTEND_IMAGE_NAME=meridian-frontend
MERIDIAN_BACKEND_HEALTH_URL=https://your-domain.example/api/health
MERIDIAN_FRONTEND_URL=https://your-domain.example/
MERIDIAN_COMPOSE_PROJECT_NAME=meridian-production
MERIDIAN_BACKUP_DIR=/secure/backup/path
```

`MYSQL_HOST` and `MYSQL_PORT` in `.env.example` support local development access from the host. The Compose-network migration scripts connect to `mysql:3306` and do not use those values. Set `MERIDIAN_CONFIRM_SCHEMA_COMPATIBLE=true` only for an explicit rollback invocation; do not store an acknowledgement in `.env.production`.

The example file intentionally defaults `MERIDIAN_REFRESH_COOKIE_SECURE` to `false` for local HTTP use. Production must override it with `true`.

Do not commit `.env.production`.

## Start the production-style stack

From the repository root:

```bash
docker compose -p meridian-production -f docker-compose.prod.yml --env-file .env.production up -d --build
```

The frontend is available at:

```text
http://localhost:8081
```

In a real deployment, put the frontend behind a TLS terminating proxy or configure Nginx directly with certificates.

## Nginx behavior

The frontend image uses `frontend/nginx.conf`:

- Serves static assets from `/usr/share/nginx/html`
- Proxies `/api/` to the `backend` service
- Falls back to `index.html` for Vue Router history-mode navigation

## Database migrations

The production Spring profile disables Flyway:

```yaml
spring:
  flyway:
    enabled: false
```

Run schema migrations before deploying the backend:

```bash
./scripts/db-migrate.sh
```

For a fresh database, use:

```bash
./scripts/db-migrate.sh --bootstrap
```

The scripts use the pinned `flyway/flyway:12.4.0-alpine` image through `docker-compose.migration.yml` and connect to `mysql:3306` on the Compose network. They do not require application image variables. Do not enable automatic Flyway migrations in production unless your release process explicitly requires it.

## Production security checklist

- Set `APP_SECURITY_JWT_SECRET` to at least 32 bytes.
- Set `MERIDIAN_WEB_CORS_ALLOWED_ORIGINS` to exact HTTPS origins.
- Keep `MERIDIAN_REFRESH_COOKIE_SECURE=true`.
- Use strong MySQL credentials.
- Do not expose MySQL outside the Docker network.
- Put the frontend behind TLS.
- Do not commit production secrets.
- Rotate the initial administrator password after the first login.
