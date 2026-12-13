# Meridian System Management Core

This document describes the Milestone 4A system-management core: organizations, roles, menus, and users. Authentication and token behavior are described in [authentication.md](authentication.md); authorization model details are described in [authorization.md](authorization.md). Organization-based row-level data permissions are described separately in [data-permissions.md](data-permissions.md).

## Scope

Milestone 4A provides the first complete management UI for:

```text
/system/users
/system/roles
/system/menus
/system/orgs
```

The system-management surface also includes global dictionary management at:

```text
/system/dicts
```

See [global-dictionary.md](global-dictionary.md) for its data model, API contracts, permissions, management page, and reusable selector.

Milestone 4B adds:

```text
/system/configs
/system/login-logs
/system/operation-logs
/profile editing
password change
durable browser regression tests
```

See [profile-and-logs.md](profile-and-logs.md) for the 4B APIs, permissions, sanitized operation logs, password-change behavior, and Playwright suite.

## Backend architecture

The backend system module is feature-first. Code for users, roles, menus, organizations, dictionaries, configuration, logs, profiles, and data-scope behavior lives under its matching `com.meridian.modules.system.<feature>` package. ArchUnit tests enforce the approved feature set and the module-level architecture rules.

For user administration, the controller depends on focused collaborators rather than a single broad service:

- `UserAdminQueryService` — user page, detail, and assigned-role reads
- `UserAdminCommandService` — create, update, logical delete, status, and password reset
- `UserRoleAssignmentService` — transactional role assignment
- `UserAdminValidator` — user, organization, role, password, data-scope, and protected-role validation
- `UserAdminAssembler` — DTO assembly and contact masking

See [backend-architecture.md](backend-architecture.md) for the full package map and enforced rules.

## Permission model

The pages are guarded by route permissions and their actions are guarded by action permissions:

| Area | List | Create | Update | Delete | Other |
| --- | --- | --- | --- | --- | --- |
| Users | `system:user:list` | `system:user:create` | `system:user:update` | `system:user:delete` | `system:user:assign-role`, `system:user:reset-password` |
| Roles | `system:role:list` | `system:role:create` | `system:role:update` | `system:role:delete` | `system:role:assign-menu` |
| Menus | `system:menu:list` | `system:menu:create` | `system:menu:update` | `system:menu:delete` |  |
| Organizations | `system:org:list` | `system:org:create` | `system:org:update` | `system:org:delete` |  |

Frontend permission checks improve the interface, but the backend remains the security boundary. Data permissions are an independent row-level layer: RBAC authorizes the operation, while the effective data scope limits which user, organization, and log rows the operation can read or mutate.

## Organizations

API:

```text
GET    /api/system/orgs
POST   /api/system/orgs
PUT    /api/system/orgs/{id}
DELETE /api/system/orgs/{id}
```

Rules:

- Organizations form a tree.
- The root organization with ID `1` cannot be deleted.
- A parent must exist, be active, and not be deleted.
- Duplicate names among active siblings are rejected at the service layer.
- Moving an organization under itself or a descendant is rejected.
- Moving an organization rebuilds descendant paths transactionally.
- Deletion is blocked when active child organizations or active users exist.
- Deletion is logical.

The UI uses a tree layout and does not support drag-and-drop. Parent selection excludes the edited organization and its descendants.

The organization list, creation parent, update target/parent, and delete target are filtered or guarded by the caller’s effective data scope. See [data-permissions.md](data-permissions.md).

## Roles

API:

```text
GET    /api/system/roles
POST   /api/system/roles
PUT    /api/system/roles/{id}
DELETE /api/system/roles/{id}
GET    /api/system/roles/{id}/menus
PUT    /api/system/roles/{id}/menus
```

Rules:

- `SUPER_ADMIN`, `SYSTEM_ADMIN`, and `USER` are built-in roles and cannot be deleted.
- `SUPER_ADMIN` cannot be updated through this API.
- Role code is immutable after create.
- A role assigned to active users cannot be disabled or deleted.
- Role deletion clears menu links and tombstones the role code in one transaction.
- Role code is uppercase and matches `^[A-Z][A-Z0-9_]{1,63}$`.

The role page includes a menu authorization tree. Selecting a child automatically adds its ancestors. Submitted IDs are deduplicated and sorted numerically.

Role create and edit also expose the required data-scope selector: 全部数据, 本组织及下级组织, 仅本组织, or 仅本人数据. The backend stores and returns this value as `dataScope`.

## Menus

API:

```text
GET    /api/system/menus
POST   /api/system/menus
PUT    /api/system/menus/{id}
DELETE /api/system/menus/{id}
```

Menu types:

| Type | Meaning | Required fields | Forbidden fields |
| --- | --- | --- | --- |
| 1 | Directory | name, parent, sort, visible, status | route, component, permission |
| 2 | Page | routePath, componentKey |  |
| 3 | Button/action | permission | routePath, componentKey |

Rules:

- Route path and permission are unique among active records.
- Permission uses the three-segment `domain:resource:action` format.
- A menu cannot be moved under itself or a descendant.
- Deletion is blocked when child menus or role assignments exist.
- Logical deletion clears route and permission values so they can be reused.
- The backend returns only `componentKey`; it never supplies executable Vue code.

The UI uses an indented tree. Type-specific form fields change with the selected type.

## Users

API:

```text
GET    /api/system/users
GET    /api/system/users/{id}
POST   /api/system/users
PUT    /api/system/users/{id}
DELETE /api/system/users/{id}
PATCH  /api/system/users/{id}/status
PATCH  /api/system/users/{id}/password
GET    /api/system/users/{id}/roles
PUT    /api/system/users/{id}/roles
```

Architecture:

- `UserAdminController` calls the focused query, command, and role-assignment services listed above.
- No controller directly accesses a mapper; controllers remain HTTP and authorization adapters.
- The existing request/response contracts and error behavior are unchanged.

Rules:

- User list responses mask email and phone.
- User creation requires a unique username, valid password, active organization, at least one active role, and `system:user:assign-role`.
- Passwords are hashed with BCrypt.
- Username and password are not changed by the update endpoint.
- User profile, organization, and role replacement is transactional; changing the role set requires `system:user:assign-role`, while submitting the unchanged role set does not.
- A user cannot disable or delete their own account.
- The configured built-in administrator cannot be disabled or deleted.
- A current `SUPER_ADMIN` must perform any `SUPER_ADMIN` role transition for another account.
- Disabled `SUPER_ADMIN` accounts retain protected-role checks using a role lookup that ignores target account status.
- Reset password requires at least 8 characters and uses the `system:user:reset-password` permission.
- Deletion is logical.
- User reads and mutations are filtered or guarded by the caller’s effective data scope; user creation and updates also require their target organization to be in scope.

## Privacy

User list and detail responses return masked contact values:

```text
email: a***@example.com
phone: 138****5678
```

Unmasked contact values require a future detail permission and are not exposed by the Milestone 4A selector APIs.

## Frontend behavior

The pages use the shared professional workbench components:

```text
PageHeader
DataToolbar
DataTable / tree rows
PaginationBar
StatusBadge
ConfirmDialog
FormDrawer
PermissionControl
```

Common behavior:

- Management actions are hidden when the current user lacks the required permission.
- Destructive and state-changing actions require confirmation.
- API errors are rendered inline and never use browser alerts.
- Create and edit forms use a drawer.
- The backend remains authoritative even when an action is hidden in the UI.


## Milestone 4B management surfaces

The system module now also exposes:

```text
/system/configs
/system/login-logs
/system/operation-logs
```

These pages are read-oriented except for the narrowly scoped configuration update. Their API contracts, permission codes, validation, and browser regression coverage are documented in [profile-and-logs.md](profile-and-logs.md).

Login and operation log queries are row-filtered by the caller’s effective data scope; see [data-permissions.md](data-permissions.md).
