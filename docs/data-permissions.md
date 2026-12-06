# Meridian Data Permissions

Meridian has two independent authorization layers:

- RBAC decides whether the authenticated user may call an operation.
- Data permissions decide which rows that operation can read or mutate.

Both checks must pass. A user with `system:user:list` but an `ORG_ONLY` scope can call the user list API, but receives only users in their current organization. A user without `system:user:list` receives the normal RBAC rejection regardless of data scope.

This phase supports explicit, role-derived, organization-based row scoping. It does not rewrite SQL transparently.

For closed hardening risks, accepted design boundaries, pipeline status, and future work, see [Known limitations and risk register](known-limitations.md).

## Scope model

Each active role stores one scope in `sys_role.data_scope`.

| API value | Database code | Meaning | Current organization required |
| --- | ---: | --- | --- |
| `ALL` | `1` | No additional data-permission row filter | No |
| `ORG_AND_CHILDREN` | `2` | The current organization and its descendants | Yes |
| `ORG_ONLY` | `3` | Only the current organization | Yes |
| `SELF` | `4` | Only rows belonging to the current user | No |

Flyway migration `V7__add_role_data_scope.sql` adds the non-null `TINYINT` column and defaults new values to `4` (`SELF`). The built-in seeds are:

| Role | Scope |
| --- | --- |
| `SUPER_ADMIN` | `ALL` |
| `SYSTEM_ADMIN` | `ALL` |
| `USER` | `SELF` |

`CUSTOM_ORG` is not an API value, database value, frontend option, or reserved implemented scope in this phase.

## Role configuration

Role management APIs expose the field as `dataScope`:

```json
{
  "name": "Regional Operator",
  "code": "REGIONAL_OPERATOR",
  "description": "Manages data in one organization tree",
  "status": 1,
  "dataScope": "ORG_AND_CHILDREN"
}
```

Role create and update requests accept exactly `ALL`, `ORG_AND_CHILDREN`, `ORG_ONLY`, or `SELF`; an unknown value is rejected as a validation error. Role responses include `dataScope`.

The two requests have different omitted-value semantics:

- On create, an omitted `dataScope` defaults to `SELF`.
- On update, an omitted or `null` `dataScope` preserves the role's persisted `dataScope`.
- On update, an explicit `dataScope` replaces the persisted value.

The role APIs remain RBAC-protected and are not themselves row-filtered by data permissions:

```text
GET    /api/system/roles
POST   /api/system/roles
PUT    /api/system/roles/{id}
```

The built-in `SUPER_ADMIN` role cannot be updated through the role API, so its seeded `ALL` scope is not editable there.

The frontend role page renders a required “数据范围” selector with these labels:

| Value | Label |
| --- | --- |
| `ALL` | 全部数据 |
| `ORG_AND_CHILDREN` | 本组织及下级组织 |
| `ORG_ONLY` | 仅本组织 |
| `SELF` | 仅本人数据 |

The selector only configures the role. The frontend does not apply data-scope filtering and does not infer the user's effective scope; ordinary client-side keyword filtering remains allowed.

## Effective scope resolution

For every row-filtered or guarded request, the backend resolves a `DataScopeContext` from current database state:

```text
authenticated user
  -> active, non-deleted role assignments
  -> broadest active role data scope
  -> active current organization and path
  -> DataScopeContext(userId, orgId, orgPath, scope)
```

The precedence is:

```text
ALL > ORG_AND_CHILDREN > ORG_ONLY > SELF
```

Therefore, if a user has multiple active roles, one active `ALL` role wins. An `ORG_AND_CHILDREN` role wins over `ORG_ONLY`, and `ORG_ONLY` wins over `SELF`. Disabled or deleted roles do not contribute a scope. If a user has no active role scope, the effective scope is `SELF`.

`ALL` and `SELF` do not require a current organization. `ORG_AND_CHILDREN` and `ORG_ONLY` do. The resolver loads the current organization only from an active, non-deleted user assignment and an active, non-deleted organization.

Data scope is resolved independently from RBAC. `SUPER_ADMIN` continues to bypass the RBAC permission-code comparison, but the built-in role's row scope is its seeded `data_scope` value (`ALL`). There is no data-scope cache; services resolve the current scope for each supported request.

## Supported APIs

Unless noted otherwise, all paths are under `/api/system`.

### Role configuration APIs

These APIs configure `dataScope` but are not row-filtered by it:

| Method and path | Permission | Data-scope behavior |
| --- | --- | --- |
| `GET /roles` | `system:role:list` | Returns role summaries with `dataScope` |
| `POST /roles` | `system:role:create` | Stores the selected or defaulted scope |
| `PUT /roles/{id}` | `system:role:update` | Stores the selected scope, or preserves the persisted scope when omitted or `null` |

### User APIs

| Method and path | Permission |
| --- | --- |
| `GET /users` | `system:user:list` |
| `GET /users/{id}` | `system:user:list` |
| `POST /users` | `system:user:create` |
| `PUT /users/{id}` | `system:user:update` |
| `DELETE /users/{id}` | `system:user:delete` |
| `PATCH /users/{id}/status` | `system:user:update` |
| `PATCH /users/{id}/password` | `system:user:reset-password` |
| `GET /users/{userId}/roles` | `system:user:assign-role` |
| `PUT /users/{userId}/roles` | `system:user:assign-role` |

### Organization APIs

| Method and path | Permission |
| --- | --- |
| `GET /orgs` | `system:org:list` |
| `POST /orgs` | `system:org:create` |
| `PUT /orgs/{id}` | `system:org:update` |
| `DELETE /orgs/{id}` | `system:org:delete` |

### Log APIs

| Method and path | Permission |
| --- | --- |
| `GET /login-logs` | `system:login-log:list` |
| `GET /operation-logs` | `system:operation-log:list` |

Other Meridian APIs are not data-permission-filtered in this phase. Adding a new surface requires explicit mapper predicates and mutation guards; no global SQL interceptor automatically extends coverage.

## Row filters

Data-scope predicates are written visibly in MyBatis mapper SQL and combine with the existing keyword, status, date, and pagination filters.

### Users

`GET /users` returns non-deleted users that match the requested filters and the caller's scope:

| Effective scope | Additional user-row filter |
| --- | --- |
| `ALL` | None |
| `ORG_AND_CHILDREN` | Target user's organization path starts with the caller organization path |
| `ORG_ONLY` | Target user's organization ID equals the caller organization ID |
| `SELF` | Target user ID equals the caller user ID |

### Organizations

`GET /orgs` returns non-deleted organizations matching the caller's scope:

| Effective scope | Additional organization-row filter |
| --- | --- |
| `ALL` | None |
| `ORG_AND_CHILDREN` | Organization is the caller organization or a descendant |
| `ORG_ONLY` | Organization ID equals the caller organization ID |
| `SELF` | Organization ID equals the caller organization ID |

`SELF` has no independent organization-row meaning, so it uses the caller organization. The tree builder nests only returned rows; it does not add out-of-scope ancestor nodes.

### Login and operation logs

Both read APIs join each log to `sys_user` and `sys_org` when a user ID is present.

| Effective scope | Additional log-row filter |
| --- | --- |
| `ALL` | None |
| `ORG_AND_CHILDREN` | Target user's organization path starts with the caller organization path |
| `ORG_ONLY` | Target user's organization ID equals the caller organization ID |
| `SELF` | Log user ID equals the caller user ID |

For every non-`ALL` scope, logs with a null `user_id` are excluded. For example, failed logins for an unknown username are visible only to `ALL`. Historical log visibility does not disappear merely because the user is later disabled or deleted.

## Mutation guards

All guards run after the ordinary target lookup and before the mutation or role replacement.

### User mutations

- Detail, update, delete, status change, password reset, and role reads/replacement first require the target user to be in scope.
- User creation requires the selected target organization to be in scope.
- User update requires both the target user's current organization and the requested destination organization to be in scope.
- Existing self-account, built-in administrator, `SUPER_ADMIN` transition, and other business validations still apply after the data-scope guard.

For a target user, the scope rules are the same as the user row filters: `ORG_AND_CHILDREN` uses organization path containment, `ORG_ONLY` uses the current organization, and `SELF` allows only the current user's account.

### Organization mutations

- Organization creation requires the parent organization to be in scope. A null/root parent is outside every organization-based scope, so only `ALL` can create a root-level organization.
- Organization update requires the target organization to be in scope. If the parent changes, the new parent must also be in scope.
- Organization deletion requires the target organization to be in scope.
- Existing root protection, sibling-name, cycle, active-child, active-user, and transactional path-rebuild rules still apply after the data-scope guard.

Login and operation logs are read-only and have no data-permission mutation guards.

## Error behavior

Errors use the existing unified API result contract.

| Condition | Code | HTTP | Message |
| --- | --- | ---: | --- |
| Target row is outside effective scope | `COMMON_0404` | `404` | `Data not found` |
| Organization-based scope has no current organization | `COMMON_0002` | `400` | `Current user has no organization` |
| Missing or unavailable target row | Existing not-found behavior | `404` | Existing module-specific message |
| Invalid request or role `dataScope` | `COMMON_0002` | `400` | Existing validation message |
| Missing RBAC permission | `AUTH_1003` | `403` | Existing authorization message |

The out-of-scope response deliberately uses `COMMON_0404`, HTTP `404`, and the exact message `Data not found`; it does not use `403` and does not reveal whether the row exists. The frontend renders these backend errors through its normal inline error handling and does not remap them.

## Testing strategy

Backend tests cover:

- Scope enum code mapping and effective-scope precedence.
- Disabled and deleted role exclusion.
- Default `SELF` when no active role scope exists.
- Missing-organization behavior for organization-based scopes.
- User, organization, login-log, and operation-log row predicates.
- Literal handling of `%`, `_`, and `|` in `ORG_AND_CHILDREN` path predicates.
- Login-log exclusion of a sibling organization under `ORG_AND_CHILDREN`.
- User and organization mutation guards.
- Role create/update `dataScope` storage, defaults, and validation.
- MySQL/Flyway migration and built-in role seeds.
- End-to-end API result codes, including exact `COMMON_0404` / `Data not found` / HTTP `404` behavior.
- A real login flow plus a MockMvc request through the Spring MVC layer against MySQL Testcontainers/Flyway for an organization-based scope with no current organization, including exact `COMMON_0002` / `Current user has no organization` / HTTP `400` behavior.

Primary backend test classes are `DataScopeResolverTest`, the system service tests for users/organizations/logs/roles, `DataPermissionsIntegrationTests`, and `RbacAuthorizationIntegrationTests`.

Frontend tests cover the role API type contract and role-page selector values, defaults, payload submission, labels, and compatibility with the existing management page.

Full verification from the repository root is:

```bash
docker compose config --quiet
cd backend && ./mvnw verify
cd ../frontend && pnpm lint && pnpm test && pnpm typecheck && pnpm build
cd .. && git diff --check
git status --short
```

Focused examples are:

```bash
cd backend && ./mvnw -pl modules/meridian-module-system -am test
cd backend && ./mvnw -pl meridian-server -am -Dtest=DataPermissionsIntegrationTests test
cd frontend && pnpm test -- src/modules/system/RoleManagementPage.test.ts
```

A passing focused run does not replace the full verification sequence above.

## Future CUSTOM_ORG extension

A future phase could add a `CUSTOM_ORG` scope and a role-to-organization association table such as `sys_role_data_org`. That extension would need:

- A new enum and database mapping.
- A migration for the association table and seeded values.
- Role APIs and UI that validate and manage the selected organization set.
- Effective-context resolution that combines custom sets without narrowing the broadest built-in scope unexpectedly.
- Explicit mapper predicates for the selected organizations.
- Explicit mutation guards for targets and destinations.
- Unit and MySQL integration tests for all supported APIs.

No such implementation exists in this phase.

## Current exclusions

Meridian data permissions currently do not include:

- `CUSTOM_ORG`
- `sys_role_data_org`
- Field-level permissions
- Multi-tenant isolation
- Data-permission caching
- A hidden SQL interceptor or automatic global row filtering

There are also no per-user scope overrides, rule expressions, or generic ownership claims for arbitrary business tables. New modules must add explicit filters and tests. See [known limitations and risk register](known-limitations.md) for status, impacts, and follow-up triggers.
