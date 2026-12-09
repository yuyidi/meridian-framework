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

Copy `.env.example` to `.env.production`, set production values, then run:

```bash
./scripts/release-deploy.sh v0.1.0
```

The release overlay, `docker-compose.release.yml`, replaces source builds with the exact images from `MERIDIAN_BACKEND_IMAGE` and `MERIDIAN_FRONTEND_IMAGE`. Database migration is executed before backend deployment through the profile-only Flyway service.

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
```

The example file intentionally defaults `MERIDIAN_REFRESH_COOKIE_SECURE` to `false` for local HTTP use. Production must override it with `true`.

Do not commit `.env.production`.

## Start the production-style stack

From the repository root:

```bash
docker compose -f docker-compose.prod.yml --env-file .env.production up -d --build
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

Run schema migrations before deploying the backend. Use one of:

- A dedicated migration job
- A controlled CI/CD step
- An operator-approved manual migration

Do not enable automatic Flyway migrations in production unless your release process explicitly requires it.

## Production security checklist

- Set `APP_SECURITY_JWT_SECRET` to at least 32 bytes.
- Set `MERIDIAN_WEB_CORS_ALLOWED_ORIGINS` to exact HTTPS origins.
- Keep `MERIDIAN_REFRESH_COOKIE_SECURE=true`.
- Use strong MySQL credentials.
- Do not expose MySQL outside the Docker network.
- Put the frontend behind TLS.
- Do not commit production secrets.
- Rotate the initial administrator password after the first login.
