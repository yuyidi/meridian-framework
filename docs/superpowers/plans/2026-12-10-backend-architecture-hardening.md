# Backend Architecture Hardening Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Harden Meridian’s backend architecture with automated boundary tests, feature-first packages, and smaller service collaborators while preserving API behavior.

**Architecture:** Keep the existing modular monolith and Maven module graph. Add architecture tests in `meridian-server`, refactor `meridian-module-system` into feature-first packages, and split the largest services by responsibility.

**Tech Stack:** Java 17, Spring Boot 4.1, Maven, ArchUnit, JUnit 5, MyBatis-Plus.

**Spec:** `docs/superpowers/specs/2026-12-10-backend-architecture-hardening-design.md`

## Global Constraints

- Do not modify any file under `frontend/`.
- Do not change API contracts.
- Do not change database schema.
- Do not introduce microservices.
- Do not add a new application framework.
- Do not push and do not create a Git tag.
- Use TDD: write failing architecture tests before refactoring.
- Preserve all existing tests.
- Commit each completed task.

---

### Task 1: Add backend architecture guardrails

**Files:**
- Modify: `backend/meridian-server/pom.xml`
- Create: `backend/meridian-server/src/test/java/com/meridian/server/architecture/BackendArchitectureTests.java`
- Create: `backend/meridian-server/src/test/java/com/meridian/server/architecture/SystemFeaturePackageTests.java`

**Interfaces:**
- Produces automated architecture rules for module boundaries, layering, and feature packages.

**Steps:**

- [ ] Add ArchUnit test dependency:

```xml
<dependency>
  <groupId>com.tngtech.archunit</groupId>
  <artifactId>archunit-junit5</artifactId>
  <version>1.4.1</version>
  <scope>test</scope>
</dependency>
```

- [ ] Create `BackendArchitectureTests` with rules for:
  - `platform` must not depend on `modules`
  - `system` must not depend on `auth`
  - controllers must not depend on mappers
  - services must not depend on controllers
  - no package cycles

- [ ] Create `SystemFeaturePackageTests` with a custom condition requiring `system` classes to live in feature packages:
  - `user`
  - `role`
  - `menu`
  - `organization`
  - `dictionary`
  - `configuration`
  - `loginlog`
  - `operationlog`
  - `profile`
  - `datascope`
  - `shared`

- [ ] Run the tests and verify they fail against the current layer-first structure.

```bash
./mvnw -pl meridian-server -Dtest='BackendArchitectureTests,SystemFeaturePackageTests' test
```

- [ ] Commit the failing tests.

```bash
git add backend/meridian-server/pom.xml backend/meridian-server/src/test/java/com/meridian/server/architecture
git commit -m "test: add backend architecture guardrails"
```

---

### Task 2: Refactor `meridian-module-system` to feature-first packages

**Files:**
- Modify: all production and test Java files under `backend/modules/meridian-module-system/src/main/java/com/meridian/modules/system`
- Modify: all test Java files under `backend/modules/meridian-module-system/src/test/java/com/meridian/modules/system`

**Interfaces:**
- Produces feature packages:
  - `system.user`
  - `system.role`
  - `system.menu`
  - `system.organization`
  - `system.dictionary`
  - `system.configuration`
  - `system.loginlog`
  - `system.operationlog`
  - `system.profile`
  - `system.datascope`
  - `system.shared`

**Steps:**

- [ ] Map every current class to one target feature package.
- [ ] Move production classes first.
- [ ] Move corresponding test classes.
- [ ] Update package declarations and imports.
- [ ] Move Spring configuration and aspect classes into the most relevant feature package or `shared`.
- [ ] Keep class names unchanged unless the task explicitly renames them.
- [ ] Run the architecture tests and verify they pass.

```bash
./mvnw -pl meridian-server -Dtest='BackendArchitectureTests,SystemFeaturePackageTests' test
```

- [ ] Run the system module tests.

```bash
./mvnw -pl modules/meridian-module-system test
```

- [ ] Commit the package refactor.

```bash
git add backend/modules/meridian-module-system
git commit -m "refactor: organize system module by feature"
```

---

### Task 3: Split `SystemUserAdminService`

**Files:**
- Create: `backend/modules/meridian-module-system/src/main/java/com/meridian/modules/system/user/service/UserAdminQueryService.java`
- Create: `backend/modules/meridian-module-system/src/main/java/com/meridian/modules/system/user/service/UserAdminCommandService.java`
- Create: `backend/modules/meridian-module-system/src/main/java/com/meridian/modules/system/user/service/UserRoleAssignmentService.java`
- Create: `backend/modules/meridian-module-system/src/main/java/com/meridian/modules/system/user/service/UserAdminValidator.java`
- Create: `backend/modules/meridian-module-system/src/main/java/com/meridian/modules/system/user/service/UserAdminAssembler.java`
- Modify: `backend/modules/meridian-module-system/src/main/java/com/meridian/modules/system/user/web/UserAdminController.java`
- Modify: related tests under `backend/modules/meridian-module-system/src/test/java/com/meridian/modules/system/user`

**Interfaces:**
- `UserAdminQueryService`
  - `detail(Long userId)`
  - `pageUsers(UserPageRequest request)`
  - `getUserRoles(Long userId)`
- `UserAdminCommandService`
  - `create(UserCreateRequest request)`
  - `update(Long userId, UserUpdateRequest request)`
  - `delete(Long userId)`
  - `changeStatus(Long userId, UserStatusRequest request)`
  - `resetPassword(Long userId, UserResetPasswordRequest request)`
- `UserRoleAssignmentService`
  - `assignUserRoles(Long userId, UserRoleAssignRequest request)`
- `UserAdminValidator`
  - validation-only operations used by query and command services
- `UserAdminAssembler`
  - entity-to-DTO mapping only

**Steps:**

- [ ] Add focused tests for query and command boundaries before changing the controller.
- [ ] Split the service into the collaborators listed above.
- [ ] Keep existing public API behavior and error codes unchanged.
- [ ] Update `UserAdminController` to depend on the new collaborators.
- [ ] Run user tests.

```bash
./mvnw -pl modules/meridian-module-system -Dtest='SystemUserAdminServiceTest,UserAdminControllerContractTest' test
```

- [ ] Run the full system module tests.

```bash
./mvnw -pl modules/meridian-module-system test
```

- [ ] Commit the split.

```bash
git add backend/modules/meridian-module-system
git commit -m "refactor: split user administration service"
```

---

### Task 4: Split `AuthService`

**Files:**
- Create: `backend/modules/meridian-module-auth/src/main/java/com/meridian/modules/auth/service/LoginService.java`
- Create: `backend/modules/meridian-module-auth/src/main/java/com/meridian/modules/auth/service/RefreshFlowService.java`
- Create: `backend/modules/meridian-module-auth/src/main/java/com/meridian/modules/auth/service/LogoutService.java`
- Create: `backend/modules/meridian-module-auth/src/main/java/com/meridian/modules/auth/service/AuthorizationSnapshotFactory.java`
- Create: `backend/modules/meridian-module-auth/src/main/java/com/meridian/modules/auth/service/AuthCookieWriter.java`
- Modify: `backend/modules/meridian-module-auth/src/main/java/com/meridian/modules/auth/web/AuthController.java`
- Modify: `backend/modules/meridian-module-auth/src/test/java/com/meridian/modules/auth/service/AuthServiceTest.java`

**Interfaces:**
- `LoginService`
  - `login(LoginRequest, HttpServletRequest, HttpServletResponse)`
- `RefreshFlowService`
  - `refresh(HttpServletRequest, HttpServletResponse)`
- `LogoutService`
  - `logout(HttpServletRequest, HttpServletResponse)`
- `AuthorizationSnapshotFactory`
  - creates role and authority snapshots from `PermissionProvider`
- `AuthCookieWriter`
  - writes and clears refresh cookies

**Steps:**

- [ ] Add focused tests for login, refresh, logout, and authorization snapshot mapping.
- [ ] Split `AuthService` into the collaborators listed above.
- [ ] Keep API behavior, token claims, and error codes unchanged.
- [ ] If a collaborator would only forward one call, omit it and record that decision.
- [ ] Run auth tests.

```bash
./mvnw -pl modules/meridian-module-auth -Dtest='AuthServiceTest' test
```

- [ ] Run the full auth module tests.

```bash
./mvnw -pl modules/meridian-module-auth test
```

- [ ] Commit the split.

```bash
git add backend/modules/meridian-module-auth
git commit -m "refactor: split authentication service"
```

---

### Task 5: Documentation and final verification

**Files:**
- Modify: `docs/architecture-overview.md`
- Modify: `docs/system-management.md`
- Modify: `docs/authentication.md`
- Create: `docs/backend-architecture.md`

**Steps:**

- [ ] Update architecture documentation with the new feature-first package structure.
- [ ] Document the architecture rules enforced by tests.
- [ ] Document the service decomposition.
- [ ] Explicitly record that frontend remains unchanged in this phase.
- [ ] Run architecture tests.

```bash
./mvnw -pl meridian-server -Dtest='BackendArchitectureTests,SystemFeaturePackageTests' test
```

- [ ] Run full backend verification.

```bash
./mvnw verify
```

- [ ] Verify frontend is unchanged.

```bash
git diff --name-only 9234a75..HEAD -- frontend
```

Expected output:

```text
(empty)
```

- [ ] Commit documentation.

```bash
git add docs
git commit -m "docs: document backend architecture hardening"
```

---

## Final Acceptance Checklist

- [ ] Architecture tests pass.
- [ ] `platform` cannot depend on `modules`.
- [ ] `system` cannot depend on `auth`.
- [ ] Controllers cannot access mappers directly.
- [ ] `meridian-module-system` uses feature-first packages.
- [ ] `SystemUserAdminService` is split.
- [ ] `AuthService` is split or justifiably reduced.
- [ ] API contracts remain unchanged.
- [ ] Backend tests pass.
- [ ] No frontend file changed.
- [ ] Documentation is updated.
- [ ] No push or tag occurred.
