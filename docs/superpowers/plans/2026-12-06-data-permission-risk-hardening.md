# Meridian Data Permission Risk Hardening Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Remove the four highest-risk data-permission gaps without expanding phase-one scope.

**Architecture:** Preserve the existing explicit mapper-filter and service-guard architecture. Role updates become backward-compatible, SQL path predicates become literal-prefix matches, and missing HTTP contracts are covered by real integration tests.

**Tech Stack:** Java 17, Spring Boot, MyBatis, H2, MySQL Testcontainers, MockMvc, Vitest, TypeScript.

**Spec:** `docs/superpowers/specs/2026-12-06-data-permission-risk-hardening-design.md`

## Global Constraints

- No `CUSTOM_ORG`.
- No `sys_role_data_org`.
- No field-level permissions.
- No multi-tenant isolation.
- No data-permission caching.
- No hidden SQL interceptor.
- Role create omitted `dataScope` still defaults to `SELF`.
- Role update omitted `dataScope` must preserve the stored value.
- Out-of-scope mutations continue to return `COMMON_0404` / HTTP 404 / `Data not found`.
- Organization-based scope with no current organization must return `COMMON_0002` / HTTP 400 / `Current user has no organization`.

---

### Task 1: Preserve role data scope on update

**Files:**
- Modify: `backend/modules/meridian-module-system/src/main/java/com/meridian/modules/system/service/SystemRoleAdminService.java`
- Modify: `backend/modules/meridian-module-system/src/test/java/com/meridian/modules/system/service/SystemRoleAdminServiceTest.java`
- Modify: `docs/data-permissions.md`

**Interfaces:**
- Consumes: `RoleUpdateRequest.dataScope()`.
- Produces: role update behavior where omitted `dataScope` preserves the existing persisted value.

- [ ] **Step 1: Write the failing test**

Rename and update the current omitted-scope update test:

```java
@Test
void updatePreservesOmittedDataScope() {
    SysRoleEntity existing = role(ROLE_ID, "Manager", "MANAGER", 1);
    existing.setDataScope(3);
    when(roleMapper.selectById(ROLE_ID)).thenReturn(existing);
    when(roleMapper.countActiveAssignedUsers(ROLE_ID)).thenReturn(0L);

    RoleDetailResponse response = service.update(
            ROLE_ID,
            new RoleUpdateRequest("Manager", "Operations", 1, null)
    );

    assertThat(existing.getDataScope()).isEqualTo(3);
    assertThat(response.dataScope()).isEqualTo(DataScope.ORG_ONLY);
}
```

- [ ] **Step 2: Run the failing test**

```bash
cd backend
./mvnw -pl modules/meridian-module-system -Dtest=SystemRoleAdminServiceTest test
```

Expected: the new test fails because omitted `dataScope` currently becomes `SELF`.

- [ ] **Step 3: Implement the minimal behavior**

In `SystemRoleAdminService.update`, use the persisted scope when the request omits `dataScope`:

```java
DataScope dataScope = request.dataScope() == null
        ? toDataScope(role.getDataScope())
        : resolveDataScope(request.dataScope());
```

Keep create behavior unchanged.

- [ ] **Step 4: Run the focused test**

```bash
cd backend
./mvnw -pl modules/meridian-module-system -Dtest=SystemRoleAdminServiceTest test
```

Expected: all role-service tests pass.

- [ ] **Step 5: Update documentation**

In `docs/data-permissions.md`, distinguish create and update behavior.

- [ ] **Step 6: Commit**

```bash
git add backend/modules/meridian-module-system/src/main/java/com/meridian/modules/system/service/SystemRoleAdminService.java \
        backend/modules/meridian-module-system/src/test/java/com/meridian/modules/system/service/SystemRoleAdminServiceTest.java \
        docs/data-permissions.md
git commit -m "fix: preserve role data scope on update"
```

---

### Task 2: Escape organization-path SQL predicates

**Files:**
- Modify: `backend/modules/meridian-module-system/src/main/java/com/meridian/modules/system/mapper/SysUserMapper.java`
- Modify: `backend/modules/meridian-module-system/src/main/java/com/meridian/modules/system/mapper/SysOrgMapper.java`
- Modify: `backend/modules/meridian-module-system/src/main/java/com/meridian/modules/system/mapper/SysLoginLogMapper.java`
- Modify: `backend/modules/meridian-module-system/src/main/java/com/meridian/modules/system/mapper/SysOperationLogMapper.java`
- Modify: `backend/modules/meridian-module-system/src/test/java/com/meridian/modules/system/mapper/SysUserMapperH2IntegrationTest.java`
- Modify: `backend/modules/meridian-module-system/src/test/java/com/meridian/modules/system/mapper/SysOrgMapperH2IntegrationTest.java`
- Modify: `backend/modules/meridian-module-system/src/test/java/com/meridian/modules/system/service/SystemLoginLogServiceTest.java`
- Modify: `backend/modules/meridian-module-system/src/test/java/com/meridian/modules/system/service/SystemOperationLogServiceTest.java`

**Interfaces:**
- Produces: literal-prefix matching for every `ORG_AND_CHILDREN` organization path predicate.

- [ ] **Step 1: Write failing SQL boundary tests**

Add fixtures and assertions that prove `%`, `_`, and sibling paths are treated literally.

- [ ] **Step 2: Run the failing tests**

```bash
cd backend
./mvnw -pl modules/meridian-module-system \
  -Dtest=SysUserMapperH2IntegrationTest,SysOrgMapperH2IntegrationTest,SystemLoginLogServiceTest,SystemOperationLogServiceTest test
```

Expected: wildcard-sensitive tests fail against the current unescaped `LIKE`.

- [ ] **Step 3: Replace path predicates**

Replace every data-scope path predicate with the equivalent of:

```sql
AND o.path LIKE CONCAT(
  REPLACE(REPLACE(REPLACE(#{scope.orgPath}, '|', '||'), '%', '|%'), '_', '|_'),
  '%'
) ESCAPE '|'
```

- [ ] **Step 4: Run the focused tests**

```bash
cd backend
./mvnw -pl modules/meridian-module-system \
  -Dtest=SysUserMapperH2IntegrationTest,SysOrgMapperH2IntegrationTest,SystemLoginLogServiceTest,SystemOperationLogServiceTest test
```

Expected: all path-boundary tests pass.

- [ ] **Step 5: Commit**

```bash
git add backend/modules/meridian-module-system
git commit -m "fix: escape data scope path filters"
```

---

### Task 3: Add missing HTTP and login-log contracts

**Files:**
- Modify: `backend/meridian-server/src/test/java/com/meridian/server/DataPermissionsIntegrationTests.java`
- Modify: `backend/modules/meridian-module-system/src/test/java/com/meridian/modules/system/service/SystemLoginLogServiceTest.java`

**Interfaces:**
- Produces: end-to-end coverage for the no-current-organization error.
- Produces: direct login-log sibling-path exclusion coverage.

- [ ] **Step 1: Write the failing integration test**

Create an `ORG_ONLY` user with `org_id = NULL`, log in, and call a data-scoped list API.

Expected failure before the fix is not a code failure but missing coverage; use the existing production contract to drive the assertion.

- [ ] **Step 2: Add login-log sibling fixture**

Add `/root-other/` and a user in it. Assert `ORG_AND_CHILDREN` excludes that organization.

- [ ] **Step 3: Run focused tests**

```bash
cd backend
./mvnw -pl modules/meridian-module-system -Dtest=SystemLoginLogServiceTest test
./mvnw -pl meridian-server -am -Dtest=DataPermissionsIntegrationTests test
```

- [ ] **Step 4: Commit**

```bash
git add backend/modules/meridian-module-system/src/test/java/com/meridian/modules/system/service/SystemLoginLogServiceTest.java \
        backend/meridian-server/src/test/java/com/meridian/server/DataPermissionsIntegrationTests.java
git commit -m "test: cover data permission boundaries"
```

---

### Task 4: Record known limitations and verify

**Files:**
- Create: `docs/known-limitations.md`
- Modify: `README.md`
- Modify: `docs/data-permissions.md`

**Interfaces:**
- Produces: a formal risk register for future work.

- [ ] **Step 1: Write the risk register**

Record:
- Fixed risks.
- Remaining design boundaries.
- CI/CD status.
- Business-scenario uncertainty.
- Future `CUSTOM_ORG` extension.

- [ ] **Step 2: Run full verification**

```bash
docker compose config --quiet
cd backend
./mvnw verify
cd ../frontend
pnpm lint
pnpm test
pnpm typecheck
pnpm build
cd ..
git diff --check
git status --short
```

- [ ] **Step 3: Commit**

```bash
git add README.md docs
git commit -m "docs: record data permission limitations"
```
