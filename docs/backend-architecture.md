# Meridian Backend Architecture

This document records the enforced backend architecture and the internal package/service structure introduced by the backend architecture hardening phase. It is the detailed companion to [architecture-overview.md](architecture-overview.md).

## Modular monolith boundaries

Meridian remains a modular monolith. The Maven modules are:

```text
backend/
├── platform/
│   ├── meridian-platform-core
│   ├── meridian-platform-web
│   ├── meridian-platform-data
│   ├── meridian-platform-security
│   └── meridian-platform-logging
├── modules/
│   ├── meridian-module-system
│   └── meridian-module-auth
└── meridian-server
```

The intended dependency direction is (`A ← B` means B depends on A):

```text
platform  ←  modules  ←  meridian-server
```

`meridian-module-auth` may depend on `meridian-module-system` because authentication uses the system module's user and permission loaders. The reverse dependency is forbidden. Platform modules are reusable technical capabilities and do not know about Meridian business modules.

## RBAC contract hardening

The `meridian-server` test suite contains executable RBAC contracts:

- Handler methods are classified as public, personal, or RBAC-protected.
- RBAC-protected handlers must declare a valid `@PreAuthorize` permission.
- Controller permissions and active `sys_menu` permissions must match exactly.
- Built-in role permission sets and token authority snapshots are pinned.
- `docs/rbac-permission-matrix.md` is generated from handler mappings and seed data.

The matrix can be regenerated with:

```bash
./scripts/update-rbac-permission-matrix.sh
```

## Automated architecture rules

The guardrails live in `backend/meridian-server/src/test/java/com/meridian/server/architecture`:

- `BackendArchitectureTests`
- `SystemFeaturePackageTests`

They are loaded through ArchUnit and exclude test classes.

| Rule | Enforced behavior |
| --- | --- |
| Platform isolation | No class in `com.meridian.platform..` may depend on `com.meridian.modules..`. |
| System/auth direction | No class in `com.meridian.modules.system..` may depend on `com.meridian.modules.auth..`. |
| Controller persistence boundary | No Spring `@Controller` or `@RestController` may depend on a class in a `..mapper..` package. |
| Service/controller direction | No Spring `@Service` may depend on a Spring controller or REST controller. |
| Project cycle safety | Top-level `com.meridian.<module>..` slices must be free of package cycles. |
| Module cycle safety | `com.meridian.modules.<module>..` slices must be free of package cycles. |
| System feature packages | Every production class under `com.meridian.modules.system..` must live in one of the approved feature packages listed below. |

Run the guardrails from the repository root with:

```bash
cd backend && ./mvnw -pl meridian-server -Dtest='BackendArchitectureTests,SystemFeaturePackageTests' test
```

## Feature-first system packages

`meridian-module-system` groups production code by business feature, not by technical layer. Each feature may contain its own `dto`, `entity`, `mapper`, `service`, and `web` packages.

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

| Feature package | Responsibility |
| --- | --- |
| `user` | User administration, role assignment, built-in administrator initialization, user DTOs and mapper |
| `role` | Role CRUD, role summaries, role-menu assignment, role DTOs, entities, and mapper |
| `menu` | Current-user navigation and menu administration, including menu models and DTOs |
| `organization` | Organization tree and organization administration |
| `dictionary` | Global dictionary types and items |
| `configuration` | System configuration values and updates |
| `loginlog` | Login-log queries and presentation |
| `operationlog` | Operation-log annotation, aspect, persistence, queries, and presentation |
| `profile` | Current-user profile, password changes, and refresh-token support |
| `datascope` | Data-scope resolution and target guards shared by system features |
| `shared` | Entities, mappers, and services used across system features, such as users, organizations, roles, and permission loading |

Only cross-feature system code belongs in `shared`. New system features should add a feature package rather than recreating root-level `dto`, `entity`, `mapper`, `service`, or `web` packages. The feature-package test fails if production classes return to those root layer packages.

Cross-feature dependencies should prefer a focused service API. This is a review convention; the current ArchUnit suite does not enforce every internal call between feature packages.

## User administration decomposition

The former `SystemUserAdminService` has been removed. `UserAdminController` now coordinates focused collaborators in `com.meridian.modules.system.user.service`:

| Collaborator | Responsibility |
| --- | --- |
| `UserAdminQueryService` | User page, detail, and assigned-role reads; delegates DTO assembly to the assembler |
| `UserAdminCommandService` | Create, update, logical delete, status change, and password reset orchestration |
| `UserRoleAssignmentService` | Role assignment validation and transactional user-role replacement |
| `UserAdminValidator` | User existence/activity, data-scope, organization, role, password, built-in administrator, and `SUPER_ADMIN` checks |
| `UserAdminAssembler` | User entity-to-DTO mapping, role lookup, organization naming, and contact masking |

The collaborators preserve the existing `/api/system/users` contracts, permissions, errors, transactions, and row-level data-scope behavior.

## Authentication decomposition

The former `AuthService` has been removed. `AuthController` now coordinates focused collaborators in `com.meridian.modules.auth.service`:

| Collaborator | Responsibility |
| --- | --- |
| `LoginService` | Credential verification, login throttling, access/refresh-token issuance, login response assembly, and success/failure login logging |
| `RefreshFlowService` | Refresh confirmation, token validation and rotation, authorization snapshot refresh, and refresh response assembly |
| `LogoutService` | Refresh confirmation enforcement, refresh-token revocation, and refresh-cookie clearing |
| `AuthorizationSnapshotFactory` | Role code and permission loading, validation, and `ROLE_*` / `PERMISSION_*` authority construction |
| `AuthCookieWriter` | Refresh-cookie reading, writing, and clearing |
| `AuthConfirmationPolicy` | Shared `X-Meridian-Refresh` constants; `RefreshFlowService` and `LogoutService` each enforce the confirmation check |

The existing `/api/auth/login`, `/api/auth/refresh`, and `/api/auth/logout` contracts, token claims, cookie attributes, error codes, and security behavior are unchanged.

## Phase constraints

The backend architecture hardening phase intentionally changed no frontend file, public API contract, or Flyway-managed database schema. `git diff --name-only 9234a75..HEAD -- frontend` must therefore produce no output for this phase.

Full backend verification remains:

```bash
cd backend && ./mvnw verify
```
