# Meridian Framework Milestone 4B: Config, Logs, Profile Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Complete Milestone 4B by adding system configuration management, login/operation log querying, personal profile editing, password changes, and a committed Playwright browser regression suite.

**Architecture:** Backend capabilities remain inside the existing Maven modules: system configuration and log querying go in `meridian-module-system`, profile/password changes stay in the authentication boundary, and operation logging uses an aspect over annotated mutating endpoints. Frontend pages reuse the existing management primitives and dynamic route allowlist. Playwright becomes a committed test dependency rather than a temporary local runner.

**Tech Stack:** Java 17, Spring Boot 4.1.3, Spring Security 7, MyBatis-Plus 3.5.17, MySQL 8, Flyway, Vue 3, TypeScript, Pinia, Vue Router, Tailwind CSS, Playwright Test.

**Spec:** `docs/superpowers/specs/2026-11-22-meridian-framework-design.md`

## Global Constraints

- Repository/product remains Meridian Framework.
- Maven groupId remains `com.meridian`.
- Java base package remains `com.meridian`.
- API prefix remains `/api`.
- Java compilation level remains 17.
- TypeScript remains strict.
- Success response code is numeric `0`; error codes remain stable strings.
- IDs crossing API boundaries remain strings.
- Security-critical configuration remains in environment files, not database rows.
- Login log and operation log APIs are read-only.
- Personal profile updates cannot change username, roles, organization, or status.
- Password change requires the current password and a new password of at least 8 characters.
- Password change invalidates all refresh tokens for the current user.
- Operation logs record sanitized request parameters and never record passwords, tokens, or cookies.
- Every task must leave `git diff --check` clean.
- Every task ends with a Git commit.
- Full backend verification is `cd backend && ./mvnw verify`.
- Full frontend verification is `cd frontend && pnpm test && pnpm typecheck && pnpm build`.

## Scope

Milestone 4B implements:

```text
1. V5 navigation and permission seed
2. System configuration query/update API and page
3. Login log query API and page
4. Operation log query API and page
5. Operation log recording for mutating system endpoints
6. Personal profile update API and page
7. Password change API and page
8. Dynamic route integration
9. Committed Playwright browser regression suite
10. Documentation and final verification
```

Not in this plan:

```text
Multi-tenant configuration
Configuration history
Log archival and export
ELK / Loki integration
Operation log UI editing
OAuth2 / SSO / MFA
Password reset by email
```

---

## API Contracts

### System configuration

```text
GET /api/system/configs
PUT /api/system/configs
```

Permissions:

```text
GET: system:config:list
PUT: system:config:update
```

`GET` response data:

```json
[
  {
    "id": "1",
    "configKey": "site.name",
    "configName": "站点名称",
    "configValue": "Meridian Framework",
    "valueType": "string",
    "description": "Default site name"
  }
]
```

`PUT` request:

```json
{
  "configs": [
    {
      "configKey": "site.name",
      "configValue": "Meridian Enterprise Framework"
    }
  ]
}
```

Rules:

- Only existing keys can be updated.
- Security-critical keys are rejected.
- Updates run in one transaction.
- Unknown keys return `COMMON_0002`.
- `updatedBy` is populated from the current authenticated user.

Allowed keys in 4B:

```text
site.name
system.default-home
```

Rejected keys:

```text
token.access-token-ttl-seconds
token.refresh-token-ttl-seconds
security.password.min-length
security.password.require-digit
security.password.require-letter
```

---

### Login logs

```text
GET /api/system/login-logs
```

Permission:

```text
system:login-log:list
```

Query:

```text
page=1
size=20
keyword=admin
result=SUCCESS|FAILED
startTime=2026-11-01T00:00:00
endTime=2026-11-30T23:59:59
```

Response data uses `PageResult`:

```json
{
  "records": [
    {
      "id": "1",
      "username": "admin",
      "userId": "1",
      "loginResult": "SUCCESS",
      "failureReason": null,
      "ip": "127.0.0.1",
      "userAgent": "Mozilla/5.0",
      "loginAt": "2026-11-24T10:00:00"
    }
  ],
  "total": 1,
  "page": 1,
  "size": 20
}
```

Rules:

- Read-only.
- `keyword` matches username or IP.
- Date filters are inclusive.
- Maximum page size remains 200.

---

### Operation logs

```text
GET /api/system/operation-logs
```

Permission:

```text
system:operation-log:list
```

Query:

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

Response data:

```json
{
  "records": [
    {
      "id": "1",
      "traceId": "trace-id",
      "userId": "1",
      "username": "admin",
      "module": "用户管理",
      "action": "创建用户",
      "method": "POST",
      "path": "/api/system/users",
      "requestParams": "{\"username\":\"new.user\"}",
      "responseCode": "0",
      "errorMessage": null,
      "costMs": 42,
      "ip": "127.0.0.1",
      "userAgent": "Mozilla/5.0",
      "operationAt": "2026-11-24T10:00:00"
    }
  ],
  "total": 1,
  "page": 1,
  "size": 20
}
```

Rules:

- Read-only.
- `keyword` matches username, module, action, path, or trace ID.
- Date filters are inclusive.
- `requestParams` is already sanitized by the recorder.
- Maximum page size remains 200.

---

### Profile

```text
GET  /api/me/profile
PUT  /api/me/profile
PATCH /api/me/password
```

Permissions:

```text
GET: authenticated
PUT: profile:self:update
PATCH: profile:self:change-password
```

Extended `GET /api/me/profile`:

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

`PUT /api/me/profile`:

```json
{
  "nickname": "Administrator",
  "email": "admin@example.com",
  "phone": "13800000000"
}
```

`PATCH /api/me/password`:

```json
{
  "currentPassword": "current-password",
  "newPassword": "new-strong-password"
}
```

Rules:

- Username, organization, roles, and status cannot be changed through profile APIs.
- Email and phone formats are validated.
- Current password must match.
- New password must be at least 8 characters.
- New password cannot equal username.
- Password change revokes every refresh token for the user.
- Password change does not attempt to invalidate already issued access tokens; short access-token lifetime remains the mitigation.

---

## Database Migration

Create:

```text
backend/meridian-server/src/main/resources/db/migration/V5__init_config_log_profile_menus.sql
```

Fixed IDs:

```text
5     profile:self:change-password button under profile page
115   /system/configs page
116   /system/login-logs page
117   /system/operation-logs page
150   system:config:update button
151   system:login-log:list page permission
152   system:operation-log:list page permission
```

The migration must:

- add the three system pages under menu `100`;
- add the config update button under `115`;
- add the profile password button under `2`;
- assign all new system menus and actions to `SUPER_ADMIN`;
- assign the three system pages and config update action to `SYSTEM_ADMIN`;
- leave ordinary `USER` access unchanged.

---

## File Structure

### Backend

```text
backend/modules/meridian-module-system/
├── src/main/java/com/meridian/modules/system/
│   ├── dto/
│   │   ├── ConfigResponse.java
│   │   ├── ConfigUpdateItemRequest.java
│   │   ├── ConfigUpdateRequest.java
│   │   ├── LoginLogPageRequest.java
│   │   ├── LoginLogResponse.java
│   │   ├── OperationLogPageRequest.java
│   │   ├── OperationLogResponse.java
│   │   ├── ProfileUpdateRequest.java
│   │   └── PasswordChangeRequest.java
│   ├── entity/
│   │   ├── SysConfigEntity.java
│   │   └── SysOperationLogEntity.java
│   ├── mapper/
│   │   ├── SysConfigMapper.java
│   │   ├── SysLoginLogMapper.java
│   │   └── SysOperationLogMapper.java
│   ├── service/
│   │   ├── SystemConfigService.java
│   │   ├── SystemLoginLogService.java
│   │   ├── SystemOperationLogService.java
│   │   ├── SystemProfileService.java
│   │   └── OperationLogRecorder.java
│   ├── annotation/
│   │   └── OperationLog.java
│   ├── aspect/
│   │   └── OperationLogAspect.java
│   └── web/
│       ├── ConfigController.java
│       ├── LoginLogController.java
│       ├── OperationLogController.java
│       └── ProfileController.java
```

### Frontend

```text
frontend/src/api/system/
├── config.ts
├── log.ts
└── profile.ts

frontend/src/modules/system/
├── ConfigPage.vue
├── LoginLogPage.vue
└── OperationLogPage.vue

frontend/src/modules/profile/
└── ProfilePage.vue

frontend/src/router/
└── route-components.ts

frontend/tests/e2e/
├── auth.spec.ts
├── system-management.spec.ts
└── profile.spec.ts

frontend/playwright.config.ts
```

---

### Task 0: V5 Navigation and Permission Seed

**Files:**
- Create: `backend/meridian-server/src/main/resources/db/migration/V5__init_config_log_profile_menus.sql`
- Test: extend `RbacAuthorizationIntegrationTests`

**Interfaces:**
- Produces the three new routes and permissions listed above.
- Produces `profile:self:change-password`.

- [ ] **Step 1: Write failing integration assertions**

Add expected permissions:

```text
profile:self:change-password
system:config:list
system:config:update
system:login-log:list
system:operation-log:list
```

Assert the new navigation paths exist under 系统管理.

- [ ] **Step 2: Create migration**

```sql
INSERT INTO sys_menu(id, parent_id, name, type, route_path, component_key, permission, icon, sort, visible, status)
VALUES
  (115, 100, '系统配置', 2, '/system/configs', 'system/configs/index', 'system:config:list', NULL, 115, 1, 1),
  (116, 100, '登录日志', 2, '/system/login-logs', 'system/login-logs/index', 'system:login-log:list', NULL, 116, 1, 1),
  (117, 100, '操作日志', 2, '/system/operation-logs', 'system/operation-logs/index', 'system:operation-log:list', NULL, 117, 1, 1);

INSERT INTO sys_menu(id, parent_id, name, type, route_path, component_key, permission, icon, sort, visible, status)
VALUES
  (150, 115, '更新系统配置', 3, NULL, NULL, 'system:config:update', NULL, 150, 1, 1);

INSERT INTO sys_menu(id, parent_id, name, type, route_path, component_key, permission, icon, sort, visible, status)
VALUES (5, 2, '修改密码', 3, NULL, NULL, 'profile:self:change-password', NULL, 5, 1, 1);

INSERT IGNORE INTO sys_role_menu(id, role_id, menu_id)
SELECT 2000 + menu.id, 1, menu.id
FROM sys_menu menu
WHERE menu.id IN (5, 115, 116, 117, 150);

INSERT IGNORE INTO sys_role_menu(id, role_id, menu_id)
VALUES
  (2100, 3, 115), (2101, 3, 116), (2102, 3, 117), (2103, 3, 150);
```

- [ ] **Step 3: Verify migration and permissions**

```bash
cd backend
./mvnw -pl meridian-server -am -Dtest=RbacAuthorizationIntegrationTests test
```

- [ ] **Step 4: Commit**

```bash
git add backend/meridian-server
git commit -m "feat: seed Meridian config and log permissions"
```

---

### Task 1: System Configuration Backend

**Files:**
- Create: `SysConfigEntity.java`
- Create: `SysConfigMapper.java`
- Create config DTOs
- Create: `SystemConfigService.java`
- Create: `ConfigController.java`
- Test: `SystemConfigServiceTest.java`

**Interfaces:**
- `listConfigs(): List<ConfigResponse>`
- `updateConfigs(ConfigUpdateRequest request): void`

- [ ] **Step 1: Write failing service tests**

Cases:

```text
1. list returns existing config rows
2. update modifies allowed keys
3. update rejects unknown keys
4. update rejects security-critical keys
5. update runs in one transaction
6. update populates updatedBy
7. update records operation log metadata through the recorder contract
```

- [ ] **Step 2: Implement entity and mapper**

Entity fields:

```text
id, configKey, configName, configValue, valueType,
description, updatedBy, updatedAt, createdAt
```

- [ ] **Step 3: Implement service and controller**

Controller:

```java
@GetMapping("/configs")
@RequirePermission("system:config:list")
public Result<List<ConfigResponse>> list()

@PutMapping("/configs")
@RequirePermission("system:config:update")
@OperationLog(module = "系统配置", action = "更新配置")
public Result<Void> update(@Valid @RequestBody ConfigUpdateRequest request)
```

- [ ] **Step 4: Verify**

```bash
cd backend && ./mvnw -pl modules/meridian-module-system test
```

- [ ] **Step 5: Commit**

```bash
git add backend/modules/meridian-module-system
git commit -m "feat: add Meridian system configuration API"
```

---

### Task 2: Login Log Query Backend

**Files:**
- Create: `SysLoginLogMapper.java`
- Create login log DTOs
- Create: `SystemLoginLogService.java`
- Create: `LoginLogController.java`
- Test: `SystemLoginLogServiceTest.java`

**Interfaces:**
- `pageLoginLogs(LoginLogPageRequest request): PageResult<LoginLogResponse>`

- [ ] **Step 1: Write failing service tests**

Cases:

```text
1. page maps IDs to strings and dates to ISO strings
2. keyword filters username or IP
3. result filter accepts SUCCESS or FAILED only
4. date range is inclusive
5. invalid date order is rejected
6. page size is capped at 200
7. read-only service does not mutate login log data
```

- [ ] **Step 2: Implement mapper and query**

Use a parameterized query with:

```text
username LIKE
ip LIKE
login_result =
login_at >=
login_at <=
ORDER BY login_at DESC, id DESC
LIMIT/OFFSET
```

- [ ] **Step 3: Implement controller**

```java
@GetMapping("/login-logs")
@RequirePermission("system:login-log:list")
public Result<PageResult<LoginLogResponse>> page(LoginLogPageRequest request)
```

- [ ] **Step 4: Verify**

```bash
cd backend && ./mvnw -pl modules/meridian-module-system test
```

- [ ] **Step 5: Commit**

```bash
git add backend/modules/meridian-module-system
git commit -m "feat: add Meridian login log query API"
```

---

### Task 3: Operation Log Query and Recording Backend

**Files:**
- Create: `SysOperationLogEntity.java`
- Create: `SysOperationLogMapper.java`
- Create operation log DTOs
- Create: `OperationLogRecorder.java`
- Create: `SystemOperationLogService.java`
- Create: `OperationLog.java`
- Create: `OperationLogAspect.java`
- Create: `OperationLogController.java`
- Test: `SystemOperationLogServiceTest.java`
- Test: `OperationLogAspectTest.java`

**Interfaces:**
- `record(OperationLogRecord record): void`
- `pageOperationLogs(OperationLogPageRequest request): PageResult<OperationLogResponse>`
- Annotation:

```java
@OperationLog(module = "用户管理", action = "创建用户")
```

- [ ] **Step 1: Write failing service tests**

Query cases:

```text
1. page maps IDs and dates correctly
2. keyword filters username/module/action/path/traceId
3. module and action filters work
4. date range is inclusive
5. invalid date order is rejected
6. page size is capped at 200
```

Recorder cases:

```text
1. records user, trace ID, method, path, and latency
2. masks password/currentPassword/newPassword/token/authorization/cookie
3. records BusinessException response code
4. records unexpected exception error message
5. log persistence failure does not fail the business operation
```

- [ ] **Step 2: Implement annotation and aspect**

Aspect requirements:

- order around annotated methods;
- resolve current user from `SecurityContextHolder`;
- resolve trace ID from request attribute;
- serialize and sanitize JSON request parameters;
- truncate parameters and error message to database limits;
- calculate cost milliseconds;
- catch and record exceptions before rethrowing;
- use `REQUIRES_NEW` transaction for log persistence;
- log persistence failures must not roll back business operations.

- [ ] **Step 3: Annotate mutating system controllers**

Annotate:

```text
Organization create/update/delete
Menu create/update/delete
Role create/update/delete
Role menu assignment
User create/update/delete/status/reset-password/role assignment
Config update
Profile update/password change
```

- [ ] **Step 4: Implement query controller**

```java
@GetMapping("/operation-logs")
@RequirePermission("system:operation-log:list")
public Result<PageResult<OperationLogResponse>> page(OperationLogPageRequest request)
```

- [ ] **Step 5: Verify**

```bash
cd backend && ./mvnw -pl modules/meridian-module-system test
```

- [ ] **Step 6: Commit**

```bash
git add backend/modules/meridian-module-system
git commit -m "feat: add Meridian operation log recording and query"
```

---

### Task 4: Profile and Password Backend

**Files:**
- Create profile/password DTOs
- Create: `SystemProfileService.java`
- Create: `ProfileController.java`
- Test: `SystemProfileServiceTest.java`

**Interfaces:**
- `updateProfile(Long userId, ProfileUpdateRequest request): ProfileResponse`
- `changePassword(Long userId, PasswordChangeRequest request): void`

- [ ] **Step 1: Write failing service tests**

Cases:

```text
1. profile detail returns current user’s email and phone
2. update changes nickname/email/phone
3. update cannot change username, roles, org, or status
4. invalid email/phone is rejected
5. password change requires correct current password
6. password change rejects short new password
7. password change rejects password equal to username
8. password change updates BCrypt hash
9. password change revokes all refresh tokens
10. profile and password updates are recorded as operation logs
```

- [ ] **Step 2: Implement service**

Rules:

- use `SystemAuthUserLoader`;
- use `PasswordEncoder`;
- use `RefreshTokenMapper` or a dedicated revoke method;
- update only profile columns with an explicit `UpdateWrapper`;
- never return password hash.

- [ ] **Step 3: Implement controller**

```java
@GetMapping("/profile")
public Result<ProfileResponse> profile()

@PutMapping("/profile")
@RequirePermission("profile:self:update")
@OperationLog(module = "个人中心", action = "更新资料")
public Result<ProfileResponse> update(@Valid @RequestBody ProfileUpdateRequest request)

@PatchMapping("/password")
@RequirePermission("profile:self:change-password")
@OperationLog(module = "个人中心", action = "修改密码")
public Result<Void> changePassword(@Valid @RequestBody PasswordChangeRequest request)
```

- [ ] **Step 4: Verify**

```bash
cd backend && ./mvnw -pl modules/meridian-module-system test
```

- [ ] **Step 5: Commit**

```bash
git add backend/modules/meridian-module-system
git commit -m "feat: add Meridian profile and password APIs"
```

---

### Task 5: Backend Integration Tests

**Files:**
- Create: `ConfigLogProfileIntegrationTests.java`

**Interfaces:**
- Consumes MySQL/Flyway and all new APIs.

- [ ] **Step 1: Write integration scenario**

Cover:

```text
1. unauthorized config/log APIs return 403
2. config list returns seeded rows
3. config update changes site name
4. config update rejects token TTL key
5. login log page returns login events
6. login log filters by keyword/result/date
7. mutating system endpoint writes operation log
8. operation log query filters by module/action/traceId/date
9. profile update changes current user’s nickname
10. profile update cannot change username/roles
11. password change requires current password
12. password change revokes refresh token
13. password change writes operation log
14. all successful responses use exact Result fields
```

- [ ] **Step 2: Run full backend verification**

```bash
cd backend && ./mvnw verify
```

- [ ] **Step 3: Commit**

```bash
git add backend/meridian-server
git commit -m "test: verify Meridian config logs and profile"
```

---

### Task 6: Frontend API Clients and Types

**Files:**
- Modify: `frontend/src/api/system/types.ts`
- Create: `frontend/src/api/system/config.ts`
- Create: `frontend/src/api/system/log.ts`
- Modify: `frontend/src/api/me.ts`
- Create or modify tests for each API module

**Interfaces:**
- `loadConfigs(): Promise<ConfigResponse[]>`
- `updateConfigs(items: ConfigUpdateItem[]): Promise<void>`
- `loadLoginLogs(request): Promise<PageResult<LoginLogResponse>>`
- `loadOperationLogs(request): Promise<PageResult<OperationLogResponse>>`
- `updateProfile(request): Promise<ProfileResponse>`
- `changePassword(request): Promise<void>`

- [ ] **Step 1: Write failing API tests**

Assert paths, methods, request bodies, and unwrapped responses.

- [ ] **Step 2: Implement clients**

Paths:

```text
/system/configs
/system/login-logs
/system/operation-logs
/me/profile
/me/password
```

- [ ] **Step 3: Verify**

```bash
cd frontend && pnpm test && pnpm typecheck
```

- [ ] **Step 4: Commit**

```bash
git add frontend/src/api
git commit -m "feat: add Meridian config log and profile API clients"
```

---

### Task 7: System Configuration Page

**Files:**
- Create: `frontend/src/modules/system/ConfigPage.vue`
- Test: `ConfigPage.test.ts`

**Interfaces:**
- Uses PageHeader, DataToolbar, DataTable, FormDrawer, ConfirmDialog.
- Updates only allowed keys.

- [ ] **Step 1: Write failing page tests**

Cases:

```text
renders config list
edit drawer updates site name
rejects unknown/security key from API error inline
update success refreshes list
permission hides update action for view-only users
```

- [ ] **Step 2: Implement page**

Do not allow key creation or deletion.

- [ ] **Step 3: Verify**

```bash
cd frontend && pnpm test && pnpm typecheck
```

- [ ] **Step 4: Commit**

```bash
git add frontend/src/modules/system
git commit -m "feat: add Meridian system configuration page"
```

---

### Task 8: Login Log Page

**Files:**
- Create: `frontend/src/modules/system/LoginLogPage.vue`
- Test: `LoginLogPage.test.ts`

**Interfaces:**
- Uses PageHeader, DataToolbar, DataTable, PaginationBar, StatusBadge.

- [ ] **Step 1: Write failing page tests**

Cases:

```text
renders login log rows
search updates page request
result filter updates page request
date range validation rejects start after end
pagination emits page update
API error renders inline
view-only route remains read-only
```

- [ ] **Step 2: Implement page**

- [ ] **Step 3: Verify**

```bash
cd frontend && pnpm test && pnpm typecheck
```

- [ ] **Step 4: Commit**

```bash
git add frontend/src/modules/system
git commit -m "feat: add Meridian login log page"
```

---

### Task 9: Operation Log Page

**Files:**
- Create: `frontend/src/modules/system/OperationLogPage.vue`
- Test: `OperationLogPage.test.ts`

**Interfaces:**
- Uses PageHeader, DataToolbar, DataTable, PaginationBar.
- Detail drawer shows sanitized request parameters.

- [ ] **Step 1: Write failing page tests**

Cases:

```text
renders operation log rows
search updates page request
module/action/trace filters update request
date range validation rejects invalid range
detail drawer shows request params and error message
pagination emits page update
API error renders inline
```

- [ ] **Step 2: Implement page**

- [ ] **Step 3: Verify**

```bash
cd frontend && pnpm test && pnpm typecheck
```

- [ ] **Step 4: Commit**

```bash
git add frontend/src/modules/system
git commit -m "feat: add Meridian operation log page"
```

---

### Task 10: Profile Editing and Password Change Page

**Files:**
- Modify: `frontend/src/modules/profile/ProfilePage.vue`
- Modify: `frontend/src/stores/user-store.ts`
- Test: `ProfilePage.test.ts`

**Interfaces:**
- Shows profile details.
- Edits nickname/email/phone.
- Changes password.
- Refreshes user store after profile update.
- Clears session after password change.

- [ ] **Step 1: Write failing page tests**

Cases:

```text
renders email and phone
profile edit updates store
profile edit hides for view-only users
password change validates minimum length
password change clears session and navigates login
API errors render inline
```

- [ ] **Step 2: Implement page**

- [ ] **Step 3: Verify**

```bash
cd frontend && pnpm test && pnpm typecheck
```

- [ ] **Step 4: Commit**

```bash
git add frontend/src/modules/profile frontend/src/stores
git commit -m "feat: add Meridian profile editing"
```

---

### Task 11: Dynamic Route Integration

**Files:**
- Modify: `frontend/src/router/route-components.ts`
- Test: `frontend/src/router/guards.test.ts`

**Interfaces:**
- Adds mappings:

```text
system/configs/index -> ConfigPage
system/login-logs/index -> LoginLogPage
system/operation-logs/index -> OperationLogPage
```

- [ ] **Step 1: Write failing route tests**

Assert all three mappings resolve to real pages and are included in `knownAuthorizationRoutePaths`.

- [ ] **Step 2: Implement mapping**

- [ ] **Step 3: Verify**

```bash
cd frontend && pnpm test && pnpm typecheck && pnpm build
```

- [ ] **Step 4: Commit**

```bash
git add frontend/src/router
git commit -m "feat: connect Meridian config and log routes"
```

---

### Task 12: Committed Playwright Suite

**Files:**
- Modify: `frontend/package.json`
- Create: `frontend/playwright.config.ts`
- Create: `frontend/tests/e2e/auth.spec.ts`
- Create: `frontend/tests/e2e/system-management.spec.ts`
- Create: `frontend/tests/e2e/profile.spec.ts`
- Create: `frontend/tests/e2e/fixtures.ts`

**Interfaces:**
- Adds script:

```json
"test:e2e": "playwright test"
```

- Uses installed Chrome channel.
- Starts frontend dev server through Playwright `webServer`.
- Assumes backend and MySQL are already healthy.

- [ ] **Step 1: Install Playwright dependency**

```bash
cd frontend
pnpm add -D @playwright/test
```

- [ ] **Step 2: Create config**

```typescript
export default defineConfig({
  testDir: './tests/e2e',
  timeout: 30_000,
  retries: process.env.CI ? 1 : 0,
  use: {
    baseURL: 'http://localhost:5173',
    channel: 'chrome',
    headless: true,
    viewport: { width: 1280, height: 720 },
    locale: 'zh-CN',
    timezoneId: 'Asia/Shanghai',
  },
  webServer: {
    command: 'pnpm dev',
    url: 'http://localhost:5173',
    reuseExistingServer: true,
  },
});
```

- [ ] **Step 3: Write tests**

Auth spec:

```text
wrong password shows error
correct login enters workbench
logout returns login
```

System spec:

```text
open user/role/menu/config/login-log/operation-log pages
config page updates site name
operation log records a user create operation
```

Profile spec:

```text
edit nickname
change password and return to login
```

- [ ] **Step 4: Verify**

```bash
cd backend && ./mvnw verify
cd ../frontend && pnpm test && pnpm typecheck && pnpm build
```

- [ ] **Step 5: Commit**

```bash
git add frontend/package.json frontend/pnpm-lock.yaml frontend/playwright.config.ts frontend/tests/e2e
git commit -m "test: add Meridian Playwright browser suite"
```

---

### Task 13: Documentation and Full Verification

**Files:**
- Modify: `README.md`
- Modify: `docs/system-management.md`
- Create: `docs/profile-and-logs.md`

**Interfaces:**
- Produces final docs and green verification.

- [ ] **Step 1: Write documentation**

Cover:

```text
configuration API and allowed keys
login log query
operation log query and recording
profile update
password change
Playwright usage
local E2E prerequisites
```

- [ ] **Step 2: Run full verification**

```bash
docker compose config --quiet
cd backend && ./mvnw verify
cd ../frontend && pnpm install --frozen-lockfile && pnpm test && pnpm typecheck && pnpm build
cd .. && git diff --check
git status --short
```

- [ ] **Step 3: Commit**

```bash
git add README.md docs
git commit -m "docs: document Meridian config logs and profile"
```

---

## Acceptance Checklist

- [ ] V5 migration adds config, log, and profile password permissions.
- [ ] Config list/update API works.
- [ ] Config page can update allowed values.
- [ ] Login log query API works.
- [ ] Login log page can search, filter, and paginate.
- [ ] Operation log query API works.
- [ ] Operation logs are recorded for mutating endpoints.
- [ ] Operation log page can search, filter, and inspect details.
- [ ] Profile update API works.
- [ ] Profile page can update nickname/email/phone.
- [ ] Password change API works.
- [ ] Password change revokes refresh tokens.
- [ ] Profile page supports password change and re-login.
- [ ] Dynamic routes map all three new pages.
- [ ] Playwright suite is committed.
- [ ] Full backend verification passes.
- [ ] Full frontend verification passes.
- [ ] Documentation is complete.
- [ ] Final Git tree is clean.

## Self-Review Result

- This plan completes the 4B split defined in the design document.
- It reuses the existing config/login/operation log tables instead of introducing new schema.
- Security-critical settings remain outside database-backed configuration.
- Profile updates remain deliberately narrow and cannot modify authorization fields.
- Operation logging is read-only from the UI and sanitized at recording time.
- Playwright becomes a durable committed dependency and test suite rather than a temporary local script.
