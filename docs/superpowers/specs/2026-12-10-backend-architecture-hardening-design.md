# Meridian Backend Architecture Hardening Design

## Status

- **Date:** 2026-12-10
- **Decision:** Approved by the project owner in conversation
- **Scope:** Backend architecture hardening only
- **Target repository:** `meridian-framework`
- **Branch target:** `backend-architecture-hardening`

## Problem

Meridian is a modular monolith with sound top-level module boundaries, but its internal package structure is still layer-first and several service classes have accumulated too much responsibility. The largest backend services are difficult to reason about, and the repository currently lacks automated architecture guardrails that prevent future drift.

This phase hardens the backend architecture without changing business behavior or touching the frontend.

## Goals

1. Enforce backend module boundaries with automated architecture tests.
2. Refactor `meridian-module-system` from layer-first packages to feature-first packages.
3. Reduce the size and responsibility of the largest backend service classes.
4. Keep the existing API contracts unchanged.
5. Keep the existing database schema unchanged.
6. Keep the current modular-monolith architecture; do not split into microservices.
7. Do not modify any frontend file.
8. Do not push and do not create a Git tag during implementation.

## Non-Goals

This phase does not:

- Modify `frontend/`.
- Split `meridian-framework` into microservices.
- Introduce a new web framework, persistence framework, or DI container.
- Introduce CQRS, event sourcing, or a message bus.
- Change the public API contract.
- Change the database schema.
- Add new business features.
- Publish or tag a release.

## Current Architecture Assessment

### Strengths

- The repository is already organized into platform, modules, and server layers.
- `platform` modules remain technical and reusable.
- `modules` contain business domains.
- `meridian-server` assembles the application.
- The current dependency graph is mostly sound:
  - `module-auth` may depend on `module-system`.
  - `module-system` must not depend on `module-auth`.
  - `platform` modules must not depend on `modules`.

### Problems

1. `meridian-module-system` is layer-first internally:

   ```text
   system/
   ├── annotation
   ├── aspect
   ├── dto
   ├── entity
   ├── initialization
   ├── mapper
   ├── model
   ├── service
   └── web
   ```

   This scatters a single business feature across many technical packages.

2. Several service classes are too large:

   - `SystemUserAdminService` — about 615 lines.
   - `SystemOrganizationService` — about 344 lines.
   - `AuthService` — about 278 lines.
   - `SystemMenuAdminService` — about 276 lines.
   - `SystemDictItemService` — about 247 lines.

3. There are no automated architecture tests that prevent:
   - `platform` depending on `modules`
   - `module-system` depending on `module-auth`
   - controllers directly accessing mappers
   - feature packages drifting back into layer-first structure
   - service classes growing without review

## Target Architecture

### 1. Modular monolith remains unchanged

The repository will continue to use:

```text
platform/
modules/
meridian-server/
```

No new Maven module is introduced in this phase.

### 2. Feature-first packages inside `meridian-module-system`

Target structure:

```text
com.meridian.modules.system/
├── user/
├── role/
├── menu/
├── organization/
├── dictionary/
├── configuration/
├── loginlog/
├── operationlog/
├── profile/
├── datascope/
└── shared/
```

Each feature package may contain its own:

```text
controller/
service/
mapper/
entity/
dto/
model/
```

Only cross-feature code remains in `shared`.

### 3. Service decomposition

Large services are split by responsibility rather than by mechanical line count.

#### `SystemUserAdminService`

Target collaborators:

- `UserAdminQueryService`
  - Read-side operations and DTO assembly.
- `UserAdminCommandService`
  - Create, update, delete, status, and password-reset orchestration.
- `UserRoleAssignmentService`
  - Role assignment and validation.
- `UserAdminValidator`
  - User, organization, password, built-in-admin, and SUPER_ADMIN checks.
- `UserAdminAssembler`
  - DTO mapping only.

#### `AuthService`

Target collaborators:

- `LoginService`
  - Login flow.
- `RefreshFlowService`
  - Refresh-token rotation and response assembly.
- `LogoutService`
  - Logout and cookie clearing.
- `AuthorizationSnapshotFactory`
  - Role and permission authority mapping.
- `AuthCookieWriter`
  - Refresh cookie writing and clearing.

If a split introduces unnecessary indirection during implementation, the implementer should keep the smallest useful subset and record the decision in the final report.

## Architecture Rules

The backend architecture tests will enforce:

1. `com.meridian.platform..` must not depend on `com.meridian.modules..`.
2. `com.meridian.modules.system..` must not depend on `com.meridian.modules.auth..`.
3. `com.meridian.modules.auth..` may depend on `com.meridian.modules.system..`.
4. Controllers must not directly depend on MyBatis mappers.
5. Services must not depend on controllers.
6. Feature packages under `system` must not access another feature’s internals except through its public service API.
7. No package cycles.
8. Backend service classes should remain below a review threshold; the initial threshold is 400 lines.
9. No class in `system` may remain in the old layer-first root packages after the refactor.
10. The frontend must remain untouched.

## Test Strategy

1. Add ArchUnit tests in `meridian-server`.
2. Write failing architecture tests first.
3. Refactor packages until the tests pass.
4. Keep all existing unit, integration, and contract tests passing.
5. Add focused tests for any new collaborator that contains business logic.
6. Prefer moving existing tests over rewriting them when behavior is unchanged.
7. Do not weaken existing tests to make the refactor pass.

## Acceptance Criteria

This phase is complete when:

1. Architecture tests exist and pass.
2. `platform` → `modules` dependencies are forbidden by tests.
3. `system` → `auth` dependencies are forbidden by tests.
4. Controllers cannot directly access mappers.
5. `meridian-module-system` uses feature-first packages.
6. `SystemUserAdminService` is split into smaller, focused collaborators.
7. `AuthService` is split or reduced through a justified minimal subset.
8. Existing API behavior remains unchanged.
9. Existing backend tests pass.
10. Frontend files remain unchanged.
11. Architecture documentation is updated.
12. No push or tag occurs.

## Rollback Strategy

- Work is isolated on `backend-architecture-hardening`.
- The branch is not pushed.
- The refactor is committed in small, verifiable phases.
- If a phase fails, the branch can be discarded or reset to the previous phase.
