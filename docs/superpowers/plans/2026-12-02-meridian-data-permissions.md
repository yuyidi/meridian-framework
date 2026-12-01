# Meridian Data Permissions Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add organization-based row-level data permissions with explicit backend scope resolution and enforce them across users, organizations, login logs, and operation logs.

**Architecture:** Add `data_scope` to `sys_role`, resolve the current user's broadest active role scope into `DataScopeContext`, and explicitly pass that context into system services and mappers. RBAC continues to authorize operations; data permissions determine visible and mutable rows. No hidden SQL interceptor or custom organization allowlist is introduced.

**Tech Stack:** Java 17, Spring Boot 4.1.3, MyBatis-Plus 3.5.17, MySQL 8, Flyway, Vue 3, TypeScript, Vitest.

**Spec:** `docs/superpowers/specs/2026-12-02-meridian-data-permissions-design.md`

## Global Constraints

- Repository/product remains Meridian Framework.
- Java base package remains `com.meridian`.
- API prefix remains `/api`.
- TypeScript remains strict.
- Success response code is numeric `0`.
- Error codes remain stable strings.
- IDs crossing API boundaries remain strings.
- Supported data scopes are exactly:
  ```text
  ALL
  ORG_AND_CHILDREN
  ORG_ONLY
  SELF
  ```
- `CUSTOM_ORG` and `sys_role_data_org` are not implemented.
- Data scope is merged from active roles using:
  ```text
  ALL > ORG_AND_CHILDREN > ORG_ONLY > SELF
  ```
- Missing active role scope defaults to `SELF`.
- Organization scope is derived from the current user's organization.
- Backend enforcement is authoritative; frontend changes are only interface improvements.
- Out-of-scope rows return `COMMON_0404` and HTTP 404.
- Missing current organization with an organization-based scope returns `COMMON_0002` and HTTP 400.
- Every task must leave `git diff --check` clean.
- Every task ends with a Git commit.
- Full backend verification is:
  ```bash
  cd backend && ./mvnw verify
  ```
- Full frontend verification is:
  ```bash
  cd frontend && pnpm lint && pnpm test && pnpm typecheck && pnpm build
  ```

---

## Task 0: V7 Role Data Scope Migration

**Files:**
- Create: `backend/meridian-server/src/main/resources/db/migration/V7__add_role_data_scope.sql`
- Modify: `backend/meridian-server/src/test/java/com/meridian/server/RbacAuthorizationIntegrationTests.java`

**Interfaces:**
- Produces `sys_role.data_scope`.
- Seeds:
  - `SUPER_ADMIN` -> `ALL`
  - `SYSTEM_ADMIN` -> `ALL`
  - `USER` -> `SELF`

- [ ] **Step 1: Write failing migration assertions**

Add integration assertions that query:

```sql
SELECT code, data_scope FROM sys_role WHERE deleted = 0
```

Expected:

```text
SUPER_ADMIN   -> 1
SYSTEM_ADMIN  -> 1
USER          -> 4
```

- [ ] **Step 2: Run the failing test**

```bash
cd backend
./mvnw -pl meridian-server -am -Dtest=RbacAuthorizationIntegrationTests test
```

Expected: fail because `data_scope` does not exist.

- [ ] **Step 3: Create V7 migration**

```sql
ALTER TABLE sys_role
  ADD COLUMN data_scope TINYINT NOT NULL DEFAULT 4
  AFTER status;

UPDATE sys_role SET data_scope = 1 WHERE code IN ('SUPER_ADMIN', 'SYSTEM_ADMIN') AND deleted = 0;
UPDATE sys_role SET data_scope = 4 WHERE code = 'USER' AND deleted = 0;
```

- [ ] **Step 4: Verify migration**

```bash
cd backend
./mvnw -pl meridian-server -am -Dtest=RbacAuthorizationIntegrationTests test
```

Expected: pass.

- [ ] **Step 5: Commit**

```bash
git add backend/meridian-server
git commit -m "feat: add Meridian role data scope"
```

---

## Task 1: Data Scope Runtime Model and Resolver

**Files:**
- Create: `backend/modules/meridian-module-system/src/main/java/com/meridian/modules/system/model/DataScope.java`
- Create: `backend/modules/meridian-module-system/src/main/java/com/meridian/modules/system/model/DataScopeContext.java`
- Create: `backend/modules/meridian-module-system/src/main/java/com/meridian/modules/system/service/DataScopeResolver.java`
- Modify: `backend/modules/meridian-module-system/src/main/java/com/meridian/modules/system/entity/SysRoleEntity.java`
- Modify: `backend/modules/meridian-module-system/src/main/java/com/meridian/modules/system/mapper/SysRoleMapper.java`
- Modify: `backend/modules/meridian-module-system/src/main/java/com/meridian/modules/system/mapper/SysOrgMapper.java`
- Create: `backend/modules/meridian-module-system/src/test/java/com/meridian/modules/system/service/DataScopeResolverTest.java`

**Interfaces:**
- `DataScope` enum:
  ```java
  ALL(1)
  ORG_AND_CHILDREN(2)
  ORG_ONLY(3)
  SELF(4)
  ```
- `DataScopeContext` record:
  ```java
  record DataScopeContext(
          Long userId,
          Long orgId,
          String orgPath,
          DataScope scope
  )
  ```
- Resolver:
  ```java
  DataScopeContext resolve(Long userId)
  ```

- [ ] **Step 1: Write failing resolver tests**

Cover:

```text
1. ALL beats every other active scope
2. ORG_AND_CHILDREN beats ORG_ONLY and SELF
3. ORG_ONLY beats SELF
4. disabled roles are ignored
5. no active roles defaults to SELF
6. missing organization with organization scope throws COMMON_0002
7. missing organization with SELF succeeds
8. context includes user, org, path, and scope
```

- [ ] **Step 2: Run failing tests**

```bash
cd backend
./mvnw -pl modules/meridian-module-system -Dtest=DataScopeResolverTest test
```

Expected: compile failure because the model and resolver do not exist.

- [ ] **Step 3: Implement scope model and resolver**

Rules:

- Add `dataScope` to `SysRoleEntity`.
- Add mapper query:
  ```sql
  SELECT r.data_scope
  FROM sys_role r
  JOIN sys_user_role ur ON ur.role_id = r.id
  JOIN sys_user u ON u.id = ur.user_id
  WHERE ur.user_id = #{userId}
    AND r.deleted = 0
    AND r.status = 1
    AND u.deleted = 0
    AND u.status = 1
  ```
- Resolve current organization through `sys_user.org_id`.
- `ORG_AND_CHILDREN` and `ORG_ONLY` require a non-null organization.
- `SELF` does not require an organization.
- `ALL` does not require an organization.

- [ ] **Step 4: Run tests**

```bash
cd backend
./mvnw -pl modules/meridian-module-system -Dtest=DataScopeResolverTest test
```

Expected: pass.

- [ ] **Step 5: Commit**

```bash
git add backend/modules/meridian-module-system
git commit -m "feat: resolve Meridian data scope"
```

---

## Task 2: Role API Data Scope Field

**Files:**
- Modify: `backend/modules/meridian-module-system/src/main/java/com/meridian/modules/system/dto/RoleCreateRequest.java`
- Modify: `backend/modules/meridian-module-system/src/main/java/com/meridian/modules/system/dto/RoleUpdateRequest.java`
- Modify: `backend/modules/meridian-module-system/src/main/java/com/meridian/modules/system/dto/RoleDetailResponse.java`
- Modify: `backend/modules/meridian-module-system/src/main/java/com/meridian/modules/system/service/SystemRoleAdminService.java`
- Modify: `backend/modules/meridian-module-system/src/test/java/com/meridian/modules/system/service/SystemRoleAdminServiceTest.java`

**Interfaces:**
- Role requests and responses expose:
  ```text
  dataScope: DataScope
  ```

- [ ] **Step 1: Write failing role tests**

Cover:

```text
1. role detail includes dataScope
2. create stores dataScope
3. update changes dataScope
4. invalid dataScope is rejected
5. default omitted/null scope is SELF
```

- [ ] **Step 2: Run failing tests**

```bash
cd backend
./mvnw -pl modules/meridian-module-system -Dtest=SystemRoleAdminServiceTest test
```

Expected: fail because role DTOs do not expose `dataScope`.

- [ ] **Step 3: Implement role dataScope support**

Use a custom Bean Validation constraint or explicit service validation so only the four enum values are accepted.

- [ ] **Step 4: Run tests**

```bash
cd backend
./mvnw -pl modules/meridian-module-system -Dtest=SystemRoleAdminServiceTest test
```

Expected: pass.

- [ ] **Step 5: Commit**

```bash
git add backend/modules/meridian-module-system
git commit -m "feat: expose Meridian role data scope"
```

---

## Task 3: User Management Data Permissions

**Files:**
- Modify: `backend/modules/meridian-module-system/src/main/java/com/meridian/modules/system/service/SystemUserAdminService.java`
- Modify: `backend/modules/meridian-module-system/src/main/java/com/meridian/modules/system/mapper/SysUserMapper.java`
- Create: `backend/modules/meridian-module-system/src/main/java/com/meridian/modules/system/service/DataScopeGuard.java`
- Modify: `backend/modules/meridian-module-system/src/test/java/com/meridian/modules/system/service/SystemUserAdminServiceTest.java`

**Interfaces:**
- `DataScopeGuard` verifies target user and organization rows.
- User list and detail receive scope filters.
- User mutations receive target guards.

- [ ] **Step 1: Write failing user-scope tests**

Cover:

```text
1. ALL list has no extra predicate
2. ORG_AND_CHILDREN filters target users by org path prefix
3. ORG_ONLY filters by exact org id
4. SELF filters by target user id
5. detail outside scope returns COMMON_0404
6. update outside scope returns COMMON_0404
7. delete outside scope returns COMMON_0404
8. status change outside scope returns COMMON_0404
9. password reset outside scope returns COMMON_0404
10. role assignment outside scope returns COMMON_0404
11. create with target org outside scope returns COMMON_0404
```

- [ ] **Step 2: Run failing tests**

```bash
cd backend
./mvnw -pl modules/meridian-module-system -Dtest=SystemUserAdminServiceTest test
```

Expected: fail because user services do not enforce data scope.

- [ ] **Step 3: Implement user scope filters and guards**

Mapper SQL conditions:

```sql
<if test="scope.scope.name() == 'ORG_AND_CHILDREN'">
  AND u.org_path LIKE CONCAT(#{scope.orgPath}, '%')
</if>
<if test="scope.scope.name() == 'ORG_ONLY'">
  AND u.org_id = #{scope.orgId}
</if>
<if test="scope.scope.name() == 'SELF'">
  AND u.id = #{scope.userId}
</if>
```

If an implementation joins `sys_user` as `u`, ensure `u.org_path` is selected or joined through `sys_org`.

Target guards use the same effective rule.

- [ ] **Step 4: Run tests**

```bash
cd backend
./mvnw -pl modules/meridian-module-system -Dtest=SystemUserAdminServiceTest test
```

Expected: pass.

- [ ] **Step 5: Commit**

```bash
git add backend/modules/meridian-module-system
git commit -m "feat: enforce Meridian user data scope"
```

---

## Task 4: Organization Management Data Permissions

**Files:**
- Modify: `backend/modules/meridian-module-system/src/main/java/com/meridian/modules/system/service/SystemOrganizationService.java`
- Modify: `backend/modules/meridian-module-system/src/main/java/com/meridian/modules/system/mapper/SysOrgMapper.java`
- Modify: `backend/modules/meridian-module-system/src/test/java/com/meridian/modules/system/service/SystemOrganizationServiceTest.java`

**Interfaces:**
- Organization tree receives a `DataScopeContext`.
- Organization create/update/delete receive target guards.

- [ ] **Step 1: Write failing organization-scope tests**

Cover:

```text
1. ALL returns all organizations
2. ORG_AND_CHILDREN returns current and descendant organizations
3. ORG_ONLY returns only current organization
4. SELF maps to current organization only
5. update outside scope returns COMMON_0404
6. delete outside scope returns COMMON_0404
7. create below an out-of-scope parent returns COMMON_0404
8. create below an in-scope parent succeeds
```

- [ ] **Step 2: Run failing tests**

```bash
cd backend
./mvnw -pl modules/meridian-module-system -Dtest=SystemOrganizationServiceTest test
```

Expected: fail because organization service does not enforce scope.

- [ ] **Step 3: Implement organization filters and guards**

Mapper SQL conditions:

```sql
<if test="scope.scope.name() == 'ORG_AND_CHILDREN'">
  AND o.path LIKE CONCAT(#{scope.orgPath}, '%')
</if>
<if test="scope.scope.name() == 'ORG_ONLY'">
  AND o.id = #{scope.orgId}
</if>
<if test="scope.scope.name() == 'SELF'">
  AND o.id = #{scope.orgId}
</if>
```

- [ ] **Step 4: Run tests**

```bash
cd backend
./mvnw -pl modules/meridian-module-system -Dtest=SystemOrganizationServiceTest test
```

Expected: pass.

- [ ] **Step 5: Commit**

```bash
git add backend/modules/meridian-module-system
git commit -m "feat: enforce Meridian organization data scope"
```

---

## Task 5: Login Log Data Permissions

**Files:**
- Modify: `backend/modules/meridian-module-system/src/main/java/com/meridian/modules/system/service/SystemLoginLogService.java`
- Modify: `backend/modules/meridian-module-system/src/main/java/com/meridian/modules/system/mapper/SysLoginLogMapper.java`
- Modify: `backend/modules/meridian-module-system/src/test/java/com/meridian/modules/system/service/SystemLoginLogServiceTest.java`

**Interfaces:**
- `pageLoginLogs` resolves the current user's `DataScopeContext` and passes it to the mapper.

- [ ] **Step 1: Write failing login-log scope tests**

Cover:

```text
1. ALL sees all logs
2. SELF sees logs with matching user_id
3. ORG_ONLY joins sys_user and filters exact org
4. ORG_AND_CHILDREN joins sys_user and filters path prefix
5. null user_id rows are visible only to ALL
```

- [ ] **Step 2: Run failing tests**

```bash
cd backend
./mvnw -pl modules/meridian-module-system -Dtest=SystemLoginLogServiceTest test
```

Expected: fail because login logs do not enforce scope.

- [ ] **Step 3: Implement login log joins and predicates**

SQL pattern:

```sql
LEFT JOIN sys_user u ON u.id = l.user_id
LEFT JOIN sys_org o ON o.id = u.org_id
```

Conditions:

```sql
<if test="scope.scope.name() == 'ORG_AND_CHILDREN'">
  AND o.path LIKE CONCAT(#{scope.orgPath}, '%')
</if>
<if test="scope.scope.name() == 'ORG_ONLY'">
  AND u.org_id = #{scope.orgId}
</if>
<if test="scope.scope.name() == 'SELF'">
  AND l.user_id = #{scope.userId}
</if>
```

For non-`ALL` scopes, ensure `l.user_id IS NOT NULL`.

- [ ] **Step 4: Run tests**

```bash
cd backend
./mvnw -pl modules/meridian-module-system -Dtest=SystemLoginLogServiceTest test
```

Expected: pass.

- [ ] **Step 5: Commit**

```bash
git add backend/modules/meridian-module-system
git commit -m "feat: enforce Meridian login log data scope"
```

---

## Task 6: Operation Log Data Permissions

**Files:**
- Modify: `backend/modules/meridian-module-system/src/main/java/com/meridian/modules/system/service/SystemOperationLogService.java`
- Modify: `backend/modules/meridian-module-system/src/main/java/com/meridian/modules/system/mapper/SysOperationLogMapper.java`
- Modify: `backend/modules/meridian-module-system/src/test/java/com/meridian/modules/system/service/SystemOperationLogServiceTest.java`

**Interfaces:**
- `pageOperationLogs` resolves and passes `DataScopeContext`.

- [ ] **Step 1: Write failing operation-log scope tests**

Cover:

```text
1. ALL sees all logs
2. SELF sees matching user_id
3. ORG_ONLY joins sys_user and filters exact org
4. ORG_AND_CHILDREN joins sys_user and filters path prefix
5. null user_id rows are visible only to All
```

- [ ] **Step 2: Run failing tests**

```bash
cd backend
./mvnw -pl modules/meridian-module-system -Dtest=SystemOperationLogServiceTest test
```

Expected: fail.

- [ ] **Step 3: Implement operation log joins and predicates**

Use the same SQL pattern as login logs, with operation log alias `ol`.

- [ ] **Step 4: Run tests**

```bash
cd backend
./mvnw -pl modules/meridian-module-system -Dtest=SystemOperationLogServiceTest test
```

Expected: pass.

- [ ] **Step 5: Commit**

```bash
git add backend/modules/meridian-module-system
git commit -m "feat: enforce Meridian operation log data scope"
```

---

## Task 7: Backend Data Permission Integration Tests

**Files:**
- Create: `backend/meridian-server/src/test/java/com/meridian/server/DataPermissionsIntegrationTests.java`

**Interfaces:**
- Consumes MySQL/Flyway and the supported APIs.

- [ ] **Step 1: Write integration scenarios**

Create users in three organizations:

```text
/root
/root/child
/outside
```

Assign data scopes:

```text
ALL
ORG_AND_CHILDREN
ORG_ONLY
SELF
```

Cover:

```text
1. V7 seeds data_scope correctly
2. ALL sees users, orgs, and logs across organizations
3. ORG_AND_CHILDREN sees root and child users/orgs/logs
4. ORG_ONLY sees only same-organization rows
5. SELF sees only own rows
6. out-of-scope user detail returns COMMON_0404
7. out-of-scope user update returns COMMON_0404
8. out-of-scope org update returns COMMON_0404
9. out-of-scope create below parent returns COMMON_0404
10. unknown-user login log is hidden from non-ALL
11. role API can update dataScope
12. exact Result fields remain unchanged
```

- [ ] **Step 2: Run focused integration tests**

```bash
cd backend
./mvnw -pl meridian-server -am -Dtest=DataPermissionsIntegrationTests test
```

Expected: pass.

- [ ] **Step 3: Run full backend verification**

```bash
cd backend
./mvnw verify
```

Expected: pass.

- [ ] **Step 4: Commit**

```bash
git add backend/meridian-server
git commit -m "test: verify Meridian data permissions"
```

---

## Task 8: Frontend Role Data Scope API and Types

**Files:**
- Modify: `frontend/src/api/system/types.ts`
- Modify: `frontend/src/api/system/role.test.ts`
- Modify: `frontend/src/api/system/role.ts`

**Interfaces:**
- Role request and response types expose:
  ```text
  dataScope: 'ALL' | 'ORG_AND_CHILDREN' | 'ORG_ONLY' | 'SELF'
  ```

- [ ] **Step 1: Write failing API tests**

Assert role create/update/list requests and responses include `dataScope`.

- [ ] **Step 2: Run failing tests**

```bash
cd frontend
pnpm test -- src/api/system/role.test.ts
```

Expected: fail.

- [ ] **Step 3: Implement type and client changes**

- [ ] **Step 4: Verify**

```bash
cd frontend
pnpm test -- src/api/system/role.test.ts
pnpm typecheck
```

Expected: pass.

- [ ] **Step 5: Commit**

```bash
git add frontend/src/api/system
git commit -m "feat: add Meridian role data scope client"
```

---

## Task 9: Frontend Role Data Scope Selector

**Files:**
- Modify: `frontend/src/modules/system/RoleManagementPage.vue`
- Modify: `frontend/src/modules/system/RoleManagementPage.test.ts`

**Interfaces:**
- Role create/edit form includes a data-scope select.
- Display labels:
  ```text
  ALL -> 全部数据
  ORG_AND_CHILDREN -> 本组织及下级组织
  ORG_ONLY -> 仅本组织
  SELF -> 仅本人数据
  ```

- [ ] **Step 1: Write failing page tests**

Cover:

```text
1. role list displays data scope label
2. create form defaults to SELF
3. create sends selected dataScope
4. edit form loads existing dataScope
5. update sends selected dataScope
6. invalid option is not rendered
```

- [ ] **Step 2: Run failing tests**

```bash
cd frontend
pnpm test -- src/modules/system/RoleManagementPage.test.ts
```

Expected: fail.

- [ ] **Step 3: Implement the selector**

Use the existing form input/select style; do not create a separate visual language.

- [ ] **Step 4: Verify**

```bash
cd frontend
pnpm test -- src/modules/system/RoleManagementPage.test.ts
pnpm typecheck
pnpm lint
```

Expected: pass.

- [ ] **Step 5: Commit**

```bash
git add frontend/src/modules/system
git commit -m "feat: configure Meridian role data scope"
```

---

## Task 10: Documentation and Full Verification

**Files:**
- Create: `docs/data-permissions.md`
- Modify: `README.md`
- Modify: `docs/system-management.md`
- Modify: `docs/authorization.md`

**Interfaces:**
- Produces final documentation and green verification.

- [ ] **Step 1: Write documentation**

Cover:

```text
scope model
role configuration
effective scope merge
supported APIs
row filters
mutation guards
error behavior
testing
future CUSTOM_ORG extension
```

- [ ] **Step 2: Run full verification**

```bash
docker compose config --quiet
cd backend && ./mvnw verify
cd ../frontend && pnpm lint && pnpm test && pnpm typecheck && pnpm build
cd .. && git diff --check
git status --short
```

- [ ] **Step 3: Commit**

```bash
git add README.md docs
git commit -m "docs: document Meridian data permissions"
```

---

## Acceptance Checklist

- [ ] V7 adds `sys_role.data_scope`.
- [ ] Seeded role scopes are correct.
- [ ] Effective scope is resolved from active roles.
- [ ] Role APIs expose and validate `dataScope`.
- [ ] Role management UI can configure scope.
- [ ] User list/detail/mutations enforce scope.
- [ ] Organization list/mutations enforce scope.
- [ ] Login log queries enforce scope.
- [ ] Operation log queries enforce scope.
- [ ] Out-of-scope rows return `COMMON_0404`.
- [ ] No `CUSTOM_ORG` or `sys_role_data_org` exists.
- [ ] Backend verification passes.
- [ ] Frontend verification passes.
- [ ] Documentation is complete.
- [ ] Git tree is clean.

## Self-Review Result

- The plan follows the approved four-scope model.
- It avoids hidden SQL rewriting and custom organization sets.
- It covers both read filters and mutation guards.
- It uses the existing role, user, organization, and log module boundaries.
- Every task is independently testable and ends with a commit.
