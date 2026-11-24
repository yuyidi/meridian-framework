# Meridian Milestone 6: Quality and Deployment Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Complete the repository’s quality, packaging, and deployment readiness layer without changing application behavior.

**Architecture:** Add static analysis and coverage to the existing Maven build, add ESLint to the frontend, add production Docker images and Nginx configuration, and extend CI to validate the full repository.

**Tech Stack:** Java 17, Maven, Checkstyle, JaCoCo, Vue 3, TypeScript, ESLint, Docker, Nginx, GitHub Actions.

**Spec:** `docs/superpowers/specs/2026-11-22-meridian-framework-design.md`

## Global Constraints

- Do not change runtime behavior.
- Do not add a new application framework.
- Backend verification remains `cd backend && ./mvnw verify`.
- Frontend verification remains `pnpm test && pnpm typecheck && pnpm build`.
- Production images must not contain source code.
- Production configuration must not contain default secrets.
- CI must remain deterministic and not require manual local services.
- Dockerfiles must be buildable from their module directories.
- Full verification must pass locally.

---

## Task 0: Add Backend Checkstyle and JaCoCo

**Files:**
- Modify: `backend/pom.xml`
- Create: `backend/checkstyle.xml`

**Interfaces:**
- `./mvnw verify` runs Checkstyle and generates JaCoCo reports.
- `./mvnw checkstyle:check` can be run independently.

- [ ] Add `maven-checkstyle-plugin` and `maven-jacoco-plugin`.
- [ ] Create a conservative Checkstyle ruleset.
- [ ] Run `./mvnw verify`.
- [ ] Commit.

---

## Task 1: Add Frontend ESLint

**Files:**
- Modify: `frontend/package.json`
- Modify: `frontend/pnpm-lock.yaml`
- Create: `frontend/eslint.config.mjs`

**Interfaces:**
- Adds script: `pnpm lint`
- Lints Vue, TypeScript, and JavaScript source.

- [ ] Install ESLint and Vue/TypeScript parser support.
- [ ] Create flat ESLint config.
- [ ] Run `pnpm lint`.
- [ ] Commit.

---

## Task 2: Add Backend Docker Image

**Files:**
- Create: `backend/Dockerfile`
- Create: `backend/.dockerignore`

**Interfaces:**
- Produces a runtime image containing only the Spring Boot JAR.
- Exposes port 8080.

- [ ] Create a multi-stage Maven build.
- [ ] Build the image locally.
- [ ] Commit.

---

## Task 3: Add Frontend Docker Image and Nginx

**Files:**
- Create: `frontend/Dockerfile`
- Create: `frontend/.dockerignore`
- Create: `frontend/nginx.conf`

**Interfaces:**
- Produces a runtime image containing only built static assets.
- Exposes port 80.
- Proxies `/api` to the backend service.
- Falls back to `index.html` for client routing.

- [ ] Create the multi-stage Node build.
- [ ] Create the Nginx configuration.
- [ ] Build the image locally.
- [ ] Commit.

---

## Task 4: Add Production Compose and Deployment Docs

**Files:**
- Create: `docker-compose.prod.yml`
- Create: `docs/deployment.md`
- Modify: `README.md`

**Interfaces:**
- Provides a reproducible production-style local stack.
- Documents required environment variables.
- Documents image build and startup commands.

- [ ] Create the production compose file.
- [ ] Create deployment documentation.
- [ ] Link it from the README.
- [ ] Commit.

---

## Task 5: Extend CI

**Files:**
- Modify: `.github/workflows/ci.yml`

**Interfaces:**
- CI runs backend verification, frontend lint/test/typecheck/build, and Docker image builds.

- [ ] Add lint and Docker build steps.
- [ ] Keep existing backend and frontend jobs.
- [ ] Commit.

---

## Task 6: Final Full Verification

**Files:**
- No new files.

**Interfaces:**
- Proves the complete milestone.

- [ ] Run:
  ```bash
  docker compose config --quiet
  cd backend && ./mvnw verify
  cd ../frontend && pnpm lint && pnpm test && pnpm typecheck && pnpm build
  docker build -t meridian-backend ./backend
  docker build -t meridian-frontend ./frontend
  cd .. && git diff --check
  ```
- [ ] Commit any remaining fixes.

---

## Acceptance Checklist

- [ ] Checkstyle and JaCoCo run in backend verification.
- [ ] ESLint runs on the frontend.
- [ ] Backend Docker image builds.
- [ ] Frontend Docker image builds.
- [ ] Nginx serves the frontend and proxies `/api`.
- [ ] Production compose exists.
- [ ] Deployment documentation exists.
- [ ] CI covers quality and packaging.
- [ ] Full local verification passes.
