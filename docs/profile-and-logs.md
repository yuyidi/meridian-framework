# Meridian Profile, Configuration, and Logs

This document describes the Milestone 4B capabilities:

- System configuration management
- Login log query
- Operation log query and recording
- Current profile editing
- Password change
- Playwright browser regression testing

Authentication and token behavior are described in [authentication.md](authentication.md). The broader role/menu/permission model is described in [authorization.md](authorization.md). The 4A management APIs are described in [system-management.md](system-management.md).

## Scope

Milestone 4B adds the following UI routes:

```text
/system/configs
/system/login-logs
/system/operation-logs
/profile
```

The frontend uses dynamic routes seeded in `V5__init_config_log_profile_menus.sql`. Hidden buttons are an interface optimization; backend permissions remain the security boundary.

## System configuration

API:

```text
GET /api/system/configs
PUT /api/system/configs
```

Permissions:

```text
GET: system:config:list
PUT: system:config:update
```

`GET` returns the seeded configuration rows. `PUT` accepts a batch of key/value pairs and updates them in one transaction. The current authenticated user is recorded in `updatedBy`.

Editable keys:

```text
site.name
system.default-home
```

Rejected security-critical keys:

```text
token.access-token-ttl-seconds
token.refresh-token-ttl-seconds
security.password.min-length
security.password.require-digit
security.password.require-letter
```

Rules:

- Only existing keys can be updated.
- Unknown and security-critical keys return `COMMON_0002`.
- Security-critical settings must remain in environment files, not database rows.
- The UI does not create or delete configuration keys.
- The UI hides the update action when `system:config:update` is missing.

## Login logs

API:

```text
GET /api/system/login-logs
```

Permission:

```text
system:login-log:list
```

Query parameters:

```text
page=1
size=20
keyword=admin
result=SUCCESS|FAILED
startTime=2026-11-01T00:00:00
endTime=2026-11-30T23:59:59
```

Rules:

- Read-only.
- `keyword` matches username or IP.
- Date filters are inclusive.
- Maximum page size is 200.
- Default ordering is `login_at DESC, id DESC`.
- IDs crossing the API boundary are strings.
- The UI supports search, result filtering, date filtering, and pagination.

## Operation logs

API:

```text
GET /api/system/operation-logs
```

Permission:

```text
system:operation-log:list
```

Query parameters:

```text
page=1
size=20
keyword=user
module=用户管理
action=创建用户
traceId=trace-id
startTime=2026-11-01T00:00:00
endTime=2026-11-30T23:59:59
```

Rules:

- Read-only.
- `keyword` matches username, module, action, path, or Trace ID.
- Date filters are inclusive.
- Maximum page size is 200.
- Default ordering is `operation_at DESC, id DESC`.
- IDs crossing the API boundary are strings.
- The UI supports search, module/action/Trace filters, date filtering, pagination, and a read-only detail drawer.

### Recording behavior

Mutating system endpoints are annotated with `@OperationLog`. The aspect records:

- Current user
- Trace ID
- Module
- Action
- HTTP method
- Path
- Sanitized request parameters
- Response code
- Error message
- Cost in milliseconds
- IP
- User-Agent
- Operation time

The recorder uses a `REQUIRES_NEW` transaction. Log persistence failure is best effort and does not roll back or fail the business operation.

Sensitive fields are recursively masked before persistence:

```text
password
currentPassword
newPassword
token
authorization
cookie
```

Request parameters and error messages are truncated to database-safe limits. The operation log UI never edits log records.

## Profile

API:

```text
GET   /api/me/profile
PUT   /api/me/profile
PATCH /api/me/password
```

Permissions:

```text
GET: authenticated
PUT: profile:self:update
PATCH: profile:self:change-password
```

`GET /api/me/profile` returns:

```json
{
  "id": "1",
  "username": "admin",
  "nickname": "System Administrator",
  "email": "admin@example.com",
  "phone": "13800000000",
  "roles": ["SUPER_ADMIN"]
}
```

`PUT /api/me/profile` accepts:

```json
{
  "nickname": "Administrator",
  "email": "admin@example.com",
  "phone": "13800000000"
}
```

Rules:

- Profile updates can change only nickname, email, and phone.
- Username, roles, organization, and status cannot be changed through profile APIs.
- Email and phone formats are validated.
- The password hash is never returned.
- The UI refreshes the current user store after a successful update.

## Password change

`PATCH /api/me/password` accepts:

```json
{
  "currentPassword": "current-password",
  "newPassword": "new-strong-password"
}
```

Rules:

- The current password must match.
- The new password must be at least 8 characters.
- The new password cannot equal the username.
- The new password is stored as a BCrypt hash.
- Every refresh token for the current user is revoked in the same transaction.
- Existing access tokens are not invalidated; short access-token lifetime remains the mitigation.
- After success, the frontend clears the local session and returns to `/login`.

## Playwright browser regression

The committed suite is located at:

```text
frontend/tests/e2e
```

Run it from `frontend`:

```bash
pnpm test:e2e
```

The suite uses the installed Chrome channel, a 1280×720 headless viewport, `zh-CN`, and `Asia/Shanghai`. Playwright starts the Vite dev server automatically and reuses an already-running server.

### Local prerequisites

The browser suite assumes the backend and MySQL are already healthy:

```bash
make db-up
make backend
```

Then run the frontend tests:

```bash
cd frontend
pnpm test:e2e
```

Credentials can be overridden with:

```text
MERIDIAN_E2E_USERNAME
MERIDIAN_E2E_PASSWORD
```

If unset, the suite falls back to `MERIDIAN_INITIAL_ADMIN_USERNAME` and `MERIDIAN_INITIAL_ADMIN_PASSWORD`, then to local defaults.

### Coverage

Authentication:

- Wrong password shows an inline error.
- Correct login enters the workbench.
- Logout returns to login.

System management:

- Opens user, role, menu, configuration, login-log, and operation-log pages.
- Updates and restores the site name.
- Verifies that user creation is recorded in the operation log.

Profile:

- Edits a dedicated test user’s nickname.
- Changes that user’s password.
- Returns to login after password change.
