# RBAC Contract Hardening Design

## Status

- **Date:** 2026-12-18
- **Decision:** Approved by the project owner in conversation
- **Scope:** Backend-only RBAC contract hardening
- **Target repository:** `meridian-framework`
- **Branch target:** `rbac-contract-hardening`

## Problem

Meridian’s RBAC implementation is functionally complete, but its permission contract is currently implicit. The same permission code is defined in three places:

1. Controller `@PreAuthorize` expressions.
2. `sys_menu` seed data.
3. Frontend route and button checks.

There is no automated guard that proves these sources remain aligned. A future endpoint, menu, or permission-code change could therefore introduce drift without failing the build.

## Goals

1. Make the RBAC permission contract executable.
2. Prevent missing `@PreAuthorize` annotations on non-public, non-personal endpoints.
3. Prevent permission-code drift between controllers and `sys_menu`.
4. Pin the built-in role permission sets.
5. Pin the JWT authorities snapshot behavior.
6. Generate and verify a human-readable permission matrix.
7. Keep the implementation backend-only.
8. Do not change API contracts, database schema, or frontend files.

## Non-Goals

This phase does not:

- Introduce role inheritance.
- Add a separate `sys_permission` table.
- Introduce a policy engine.
- Add field-level permissions.
- Add `CUSTOM_ORG`.
- Add multi-tenant isolation.
- Change frontend code.

## Current Endpoint Categories

The contract must distinguish three endpoint categories.

### Public endpoints

These are intentionally permit-all and must not have `@PreAuthorize`:

```text
POST /api/auth/login
POST /api/auth/refresh
POST /api/auth/logout
GET  /api/health
GET  /actuator/health
GET  /v3/api-docs/**
GET  /swagger-ui/**
GET  /swagger-ui.html
```

### Personal authenticated endpoints

These are authenticated but intentionally do not use a global RBAC permission:

```text
GET /api/me/menus
GET /api/me/permissions
GET /api/me/profile
```

### RBAC-protected endpoints

All remaining Meridian module endpoints must:

- Be annotated with `@PreAuthorize`.
- Use exactly one `hasAuthority('PERMISSION_<code>')` expression.
- Use a permission code matching `PermissionCodeValidator`.
- Reference an active permission in `sys_menu`.

## Contract Rules

### Rule 1: Handler coverage

Every handler method under `com.meridian.modules` must be classified as:

- public,
- personal authenticated,
- or RBAC-protected.

Only the explicit allowlists above may omit `@PreAuthorize`.

### Rule 2: Permission expression

RBAC-protected handlers must use:

```java
@PreAuthorize("hasAuthority('PERMISSION_<code>')")
```

Unsupported SpEL forms fail the contract test.

### Rule 3: Permission-code validity

Extracted permission codes must pass `PermissionCodeValidator.isValid`.

### Rule 4: Controller / menu alignment

The set of permission codes referenced by RBAC-protected handlers must equal:

```sql
SELECT DISTINCT permission
FROM sys_menu
WHERE deleted = 0
  AND status = 1
  AND permission IS NOT NULL
```

This proves:

- No controller uses a missing permission.
- No active menu permission is unused.
- No spelling drift exists between code and data.

### Rule 5: Built-in role matrix

The contract must pin:

- `USER`
- `SYSTEM_ADMIN`
- `SUPER_ADMIN`

`SUPER_ADMIN` must receive every active permission. Ordinary built-in roles must receive exactly their seeded permission sets.

### Rule 6: Token authorities snapshot

The contract must prove:

- Login embeds the current role and permission authorities.
- Refresh reloads authorities.
- A role or permission change does not mutate an already issued access token.
- Refresh or token expiry is required for authorization changes to take effect.

### Rule 7: Permission matrix document

A generated document must contain:

- HTTP method.
- Request path.
- Permission code.
- Built-in role permission sets.

The document must be checked by an automated test. It may be regenerated with an explicit update flag.

## Test Strategy

1. Add `RbacContractIntegrationTests`.
2. Add `RbacPermissionMatrixDocumentTests`.
3. Use Spring MVC handler mapping introspection.
4. Use MySQL Testcontainers and Flyway seed data.
5. Assert exact sets, not subset containment.
6. Fail with actionable diffs listing missing or extra permissions.
7. Run full backend verification.

## Acceptance Criteria

1. All non-public, non-personal module endpoints have `@PreAuthorize`.
2. Every extracted permission code is valid.
3. Controller permission set equals active `sys_menu` permission set.
4. Built-in role permission sets are pinned.
5. `SUPER_ADMIN` receives all active permissions.
6. Token authorities snapshot behavior is pinned.
7. `docs/rbac-permission-matrix.md` exists and is generated from code and data.
8. The matrix document test prevents drift.
9. Full backend verification passes.
10. No frontend file changes.

## Rollback Strategy

- Work is isolated on `rbac-contract-hardening`.
- The phase is test and documentation heavy.
- No production behavior is intentionally changed.
- If a contract rule proves too strict, the branch can be adjusted before merge.
