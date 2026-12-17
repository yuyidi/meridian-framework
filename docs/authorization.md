# Meridian Authorization

This document describes the Milestone 3 role-based access control (RBAC) model. Authentication and token handling are described in [authentication.md](authentication.md). Row-level data permissions are a separate layer and are documented in [data-permissions.md](data-permissions.md).

## Role, menu, and permission model

Authorization data is stored in five tables:

| Table | Purpose |
| --- | --- |
| `sys_user` | Active and disabled user records |
| `sys_role` | Role definitions, such as `SUPER_ADMIN`, `USER`, and `SYSTEM_ADMIN`, including `data_scope` |
| `sys_menu` | Navigation directories, routable pages, and action permissions |
| `sys_user_role` | User-to-role assignments |
| `sys_role_menu` | Role-to-menu/action assignments |

A menu row uses `type` to select its behavior:

- `1`: navigation directory
- `2`: routable page
- `3`: button or other action permission

Directory and page rows carry route information. Action rows carry a `permission` code. A routable page may also declare a permission to protect direct navigation. The backend returns only the `component_key`; the frontend maps that key to a locally bundled Vue component. The backend never supplies executable Vue code.

An ordinary user's visible navigation and permission set is the union of all active, non-deleted role assignments:

```text
user → sys_user_role → active role → sys_role_menu → active menu/action
```

Disabled, deleted, or hidden navigation is not returned. Disabled or deleted action rows do not contribute permissions.

The initial development administrator is assigned the built-in `SUPER_ADMIN` role. Migration data also defines:

- `USER`: workbench and view-only profile access, including `profile:self:view`
- `SYSTEM_ADMIN`: common workbench/profile access plus `profile:self:update`, the system navigation tree, and all Milestone 3 system action permissions

## SUPER_ADMIN special behavior

`SUPER_ADMIN` is a built-in role code, not merely a seeded role.

For a user who currently has this role:

- Menus come from every active, visible navigation row, regardless of `sys_role_menu`.
- Permissions come from every active permission declaration in `sys_menu`, regardless of `sys_role_menu`.
- Login and refresh load every active permission declaration into the token, so official `@PreAuthorize` checks use the matching `PERMISSION_*` authority.
- The frontend treats the role code as sufficient for every route and button permission check.

The role is protected in two additional ways:

- Only a current `SUPER_ADMIN` may add or remove `SUPER_ADMIN`, including demotion of another current `SUPER_ADMIN`.
- A current `SUPER_ADMIN` may not remove `SUPER_ADMIN` from their own account.
- Its role-menu assignment cannot be changed through the API.

These rules avoid accidentally removing or fragmenting the built-in administrator escape role.

## Normal user authorization flow

A normal user's authorization data is resolved from the database:

1. The user signs in and receives an access token containing the current `ROLE_*` and `PERMISSION_*` authorities.
2. The frontend loads `GET /api/me/profile`, `GET /api/me/menus`, and `GET /api/me/permissions`.
3. The profile roles, menu tree, and permission codes are stored in the authorization store.
4. The frontend registers authorized dynamic routes and renders only authorized navigation and actions.
5. Spring Security method authorization checks the authority snapshot on every protected API call.

Role and permission assignments made after login do not mutate an issued token. They become effective after refresh or access-token expiry. This is the agreed stateless bearer-token tradeoff.

## Permission naming format

Permission codes use exactly three colon-separated segments:

```text
domain:resource:action
```

Examples:

```text
profile:self:view
profile:self:update
system:user:list
system:user:assign-role
system:role:assign-menu
system:menu:list
```

Each segment starts with a lowercase letter and may continue with lowercase letters, digits, or hyphens. Backend permission declarations are validated with this format before they enter the authority namespace.

Spring Security authorities use separate prefixes so role and permission names cannot collide:

- Role `SYSTEM_ADMIN` becomes `ROLE_SYSTEM_ADMIN`.
- Permission `system:user:list` becomes `PERMISSION_system:user:list`.

Developers should reference the unprefixed role and permission codes in Meridian APIs and components; the prefixes are an internal Spring Security representation.

## Data permissions and RBAC

RBAC answers “may this user perform this operation?” Data permissions answer “which rows may this operation read or mutate?” The backend resolves the broadest active-role data scope and enforces it independently. Both checks must pass.

Supported scopes and their row predicates are documented in [data-permissions.md](data-permissions.md). Frontend menus and buttons remain UX policy; they do not replace backend RBAC or data-scope enforcement.

## Frontend route permission behavior

After authentication, the frontend stores the authorized menu tree. It recursively uses only visible rows of types `1` and `2` for navigation. Type `3` rows are action permissions and do not create navigation entries.

For every visible type-`2` menu with a route path, the router registers a child route under the application shell. The menu's `component_key` is resolved through a local component map. The menu's optional permission is placed in route metadata.

The behavior is:

- An authenticated user with the route permission can navigate normally.
- An authenticated user without the route permission is redirected to `/403`.
- A known authorization path that was not assigned to the user does not expose an empty application shell; it also redirects to `/403`.
- A path that is not a known authorization path remains a normal `404`.
- `/403` is a real frontend route and can be visited directly by an authenticated user to see the forbidden state.
- Dynamic component lookup never evaluates backend-provided code.

Frontend checks improve navigation and user experience, but they are not a security boundary. A user can still send HTTP requests directly.

## Button permission behavior

Use `PermissionControl` for buttons and links that require an action permission:

```vue
<PermissionControl permission="profile:self:update">
  Edit profile
</PermissionControl>
```

The control renders its content only when:

- the current user has the exact permission, or
- the current user has the `SUPER_ADMIN` role.

An unauthorized control is removed from the DOM rather than merely hidden with CSS. A control whose permission is present but whose `disabled` property is true renders as a disabled native button or inaccessible link. For example, the profile page's `Edit profile` action requires `profile:self:update`; a view-only user does not see it.

Like route checks, button behavior is UX policy. The backend must independently enforce the corresponding API permission.

## Backend permission boundary

All Meridian API requests require authentication unless they are explicitly public, such as login, refresh, logout, health, or API documentation endpoints.

Protected system operations use Spring Security's official method security:

```java
@PreAuthorize("hasAuthority('PERMISSION_system:user:list')")
```

`@EnableMethodSecurity` activates the interceptor. It requires an authenticated Meridian token, checks the exact authority, and throws `AccessDeniedException` when denied. `SecurityAuthorizationExceptionHandler` converts that exception to the unified `AUTH_1003` response with HTTP `403`.

Unauthenticated API requests return HTTP `401`. A disabled user's unexpired access token remains authenticated, but cannot refresh and may be filtered by business queries. The backend is the authoritative boundary; hiding a menu or button does not protect an API.

Supported system-management requests additionally pass a row-level data-scope check after authorization. Out-of-scope targets return `COMMON_0404` with HTTP `404`; see [data-permissions.md](data-permissions.md).

## Executable RBAC contract

The backend has automated contract tests that keep the RBAC model from drifting:

- Every module handler is classified as public, personal, or RBAC-protected.
- Every RBAC-protected handler must use a `hasAuthority('PERMISSION_<code>')` expression.
- Permission codes must pass `PermissionCodeValidator`.
- Controller permission codes and active `sys_menu` permission codes must match exactly.
- Built-in role permission sets are pinned.
- Login and refresh token authority snapshots are pinned.
- `SUPER_ADMIN` must receive every active permission.

The generated endpoint and role matrix is maintained at [rbac-permission-matrix.md](rbac-permission-matrix.md).

Regenerate the matrix after changing controllers or seeded permissions:

```bash
./scripts/update-rbac-permission-matrix.sh
```

The comparison test fails when the checked-in matrix no longer matches code and seed data.

## Role-menu assignment API

Milestone 3 exposes the minimal assignment APIs needed to exercise RBAC:

```text
GET /api/system/roles
    Permission: system:role:list

GET /api/system/roles/{roleId}/menus
    Permission: system:role:assign-menu

PUT /api/system/roles/{roleId}/menus
    Permission: system:role:assign-menu
```

The assignment request has this shape:

```json
{
  "menuIds": ["100", "101", "110"]
}
```

Rules:

- The role must exist, be enabled, and not be deleted.
- `SUPER_ADMIN` menu assignments cannot be modified.
- Menu/action IDs must identify enabled, non-deleted, visible menu records.
- At least one ID is required.
- The API replaces the role's complete menu/action assignment set.
- Required ancestor directories are added automatically.
- Cyclic menu ancestry is rejected.
- Deletion and insertion happen in one database transaction, so a failure cannot leave a partially replaced assignment.

`GET /api/system/menus` returns the administration tree for building the assignment interface. It requires `system:menu:list`.

## User-role assignment API

Milestone 3 also exposes user listing and role assignment APIs:

```text
GET  /api/system/users
     Permission: system:user:list

GET  /api/system/users/{userId}/roles
     Permission: system:user:assign-role

PUT  /api/system/users/{userId}/roles
     Permission: system:user:assign-role
```

The user list supports `keyword`, `status`, `page`, and `size` query parameters. User create and update also require `system:user:assign-role` whenever the request assigns or changes roles. The assignment request has this shape:

```json
{
  "roleIds": ["2"]
}
```

Rules:

- The target user and every requested role must exist, be enabled, and not be deleted.
- At least one role ID is required.
- Only a current `SUPER_ADMIN` may include `SUPER_ADMIN` in the request or replace the roles of a user who currently has `SUPER_ADMIN`.
- A current `SUPER_ADMIN` cannot remove their own `SUPER_ADMIN` role.
- The API replaces the user's complete role set.
- Deletion and insertion happen in one database transaction.

## Disabled and deleted records

Authorization queries ignore disabled and soft-deleted records:

- Disabled users cannot log in or refresh; their existing access token remains valid until it expires.
- Deleted users cannot log in or refresh; their existing access token also remains valid until it expires.
- Disabled or deleted roles do not contribute menus, permissions, or role codes.
- Disabled or deleted roles also do not contribute a data-permission scope.
- Disabled, deleted, or hidden menus do not appear in navigation.
- Disabled or deleted menu/action rows do not contribute permissions.
- Assignment APIs reject disabled or deleted target users, roles, and menus.

This policy ensures stale assignments cannot reintroduce access after an administrator disables or deletes the underlying record.

## Milestone 4 management UI boundary

Milestone 3 closes authorization behavior, not full system-management CRUD. The current system pages are placeholders connected to permission-gated routes. They demonstrate that authorized users can reach the module while unauthorized users receive `/403`.

Milestone 4 will add the complete user, role, menu, organization, and configuration management UI and the remaining CRUD APIs. Ordinary-user authorization behavior is covered by backend integration tests and frontend route/button tests in Milestone 3; building a full ordinary-user management form is intentionally deferred.
