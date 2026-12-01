# Meridian Data Permissions Design

- Date: 2026-12-02
- Status: approved scope, pending implementation planning
- Scope: Milestone 8 generic capability, phase 1

## 1. Goal

Add organization-based row-level data permissions to Meridian Framework. A user's roles determine the data range available through supported read and mutation APIs. RBAC continues to control whether an operation is allowed; data permissions control which rows that operation can read or change.

## 2. Confirmed scope decision

Phase 1 supports these data scopes:

```text
ALL
ORG_AND_CHILDREN
ORG_ONLY
SELF
```

`CUSTOM_ORG` is intentionally excluded. Therefore this milestone does not create `sys_role_data_org`.

The user's current organization derives organization-based scopes. No separate organization allowlist is stored.

## 3. Non-goals

This phase does not implement:

- Custom organization sets
- Field-level permissions
- Rule expressions
- Multi-tenant isolation
- Data permission caching
- Automatic SQL rewriting through hidden interceptors
- Row ownership for arbitrary business tables
- Data-permission version history
- Per-user overrides separate from roles

## 4. Data model

Add one column to `sys_role`:

```text
data_scope TINYINT NOT NULL DEFAULT 4
```

Enum mapping:

```text
1 = ALL
2 = ORG_AND_CHILDREN
3 = ORG_ONLY
4 = SELF
```

Migration also sets:

```text
SUPER_ADMIN   -> ALL
SYSTEM_ADMIN  -> ALL
USER          -> SELF
```

No new association table is created.

## 5. Effective scope

A user may have multiple active roles. The effective scope is the broadest active role scope:

```text
ALL > ORG_AND_CHILDREN > ORG_ONLY > SELF
```

Rules:

- Disabled or deleted roles are ignored.
- A user with any active `ALL` role receives `ALL`.
- If no active role defines a scope, the effective scope is `SELF`.
- `SUPER_ADMIN` continues to receive all permissions and is seeded as `ALL`.
- Data permission is evaluated independently from RBAC; both checks must pass.

## 6. Runtime model

Create a backend value object:

```text
DataScopeContext
```

Fields:

```text
userId
orgId
orgPath
scope
```

Resolution flow:

```text
current authenticated user
  -> load active roles
  -> merge role data scopes
  -> load current organization path
  -> build DataScopeContext
```

Services explicitly pass `DataScopeContext` to mappers. No hidden MyBatis interceptor is used in phase 1.

Rationale:

- SQL conditions remain visible in mapper XML or annotations.
- Tests can assert exact predicates.
- Debugging is easier.
- Future automation can be added after the explicit model is stable.

## 7. Supported API surfaces

Phase 1 applies data permissions to:

```text
GET /api/system/users
GET /api/system/users/{id}
PUT /api/system/users/{id}
DELETE /api/system/users/{id}
PATCH /api/system/users/{id}/status
PATCH /api/system/users/{id}/password
PUT /api/system/users/{userId}/roles

GET /api/system/orgs
PUT /api/system/orgs/{id}
DELETE /api/system/orgs/{id}

GET /api/system/login-logs
GET /api/system/operation-logs
```

Create operations follow the caller's permitted organization:

- Organization creation is allowed only under an organization inside the caller's scope. `ALL` may create below any active organization.
- User creation is allowed only when the target organization is inside the caller's scope.

## 8. Row filters

### 8.1 Users

For `ALL`:

```text
no additional row filter
```

For `ORG_AND_CHILDREN`:

```text
target user organization path starts with caller organization path
```

For `ORG_ONLY`:

```text
target user organization id equals caller organization id
```

For `SELF`:

```text
target user id equals caller user id
```

Mutation guards use the same rule as list filtering.

### 8.2 Organizations

For `ALL`:

```text
all active organizations
```

For `ORG_AND_CHILDREN`:

```text
organization is the caller organization or a descendant
```

For `ORG_ONLY` and `SELF`:

```text
organization is the caller organization
```

`SELF` has no independent organization-row meaning, so it maps to the caller organization only.

Mutation guards use the same rule.

### 8.3 Login logs

For `ALL`:

```text
no additional row filter
```

For `ORG_AND_CHILDREN` and `ORG_ONLY`:

```text
join sys_user and filter by the target user's organization path
```

For `SELF`:

```text
login log user_id equals caller user id
```

Rows with a null `user_id`, such as unknown-user failures, are visible only to `ALL`.

### 8.4 Operation logs

For `ALL`:

```text
no additional row filter
```

For `ORG_AND_CHILDREN` and `ORG_ONLY`:

```text
join sys_user and filter by the target user's organization path
```

For `SELF`:

```text
operation log user_id equals caller user id
```

Rows with a null `user_id` are visible only to `ALL`.

## 9. Role management API

Role responses include:

```text
dataScope
```

Role create and update requests accept:

```text
dataScope: ALL | ORG_AND_CHILDREN | ORG_ONLY | SELF
```

Validation rejects unknown values.

The frontend role page adds a data-scope selector.

## 10. Frontend behavior

Role management exposes the four supported scopes:

```text
全部数据
本组织及下级组织
仅本组织
仅本人数据
```

Data-permission filtering itself is backend-enforced. The frontend does not attempt to filter rows client-side.

Management list APIs continue to use the existing table and pagination components.

## 11. Error contract

If a target row is outside the caller's effective scope:

```text
code: COMMON_0404
message: Data not found
status: 404
```

Using `404` avoids leaking the existence of rows outside the caller's scope.

If the caller has no current organization but an organization-based scope is required:

```text
code: COMMON_0002
message: Current user has no organization
status: 400
```

## 12. Testing

### Backend unit tests

Cover:

- Data-scope merge precedence
- Disabled-role exclusion
- Default `SELF` scope
- User row filters
- Organization row filters
- Login-log filters
- Operation-log filters
- Mutation guard rejection
- Missing organization error
- Role create/update validation

### Backend integration tests

Cover with MySQL/Flyway:

- V7 migration adds `data_scope`
- Seeded role values are correct
- `ALL` sees all supported rows
- `ORG_AND_CHILDREN` sees own and descendant rows
- `ORG_ONLY` sees only same-organization rows
- `SELF` sees only own user/log rows
- Out-of-scope mutations return `COMMON_0404`
- Unknown-user login logs are hidden from non-`ALL` scopes
- Existing RBAC behavior remains unchanged

### Frontend tests

Cover:

- Role API `dataScope` mapping
- Role form validation
- Data-scope selector rendering
- Existing management pages remain compatible

## 13. Acceptance criteria

- `sys_role.data_scope` exists with correct seeded values.
- Effective data scope is resolved from active roles.
- Supported user, organization, and log APIs enforce row-level scope.
- Mutations outside scope return `COMMON_0404`.
- Role APIs expose and validate `dataScope`.
- Role management UI can configure the four scopes.
- No `CUSTOM_ORG` or `sys_role_data_org` is introduced.
- Backend and frontend verification pass.

## 14. Future extensions

Later milestones may add:

- `CUSTOM_ORG`
- `sys_role_data_org`
- Field-level permissions
- Data permission caching
- Delegated administration
- Business-table ownership conventions
- Automatic query integration
