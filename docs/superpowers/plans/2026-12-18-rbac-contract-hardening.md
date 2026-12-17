# RBAC Contract Hardening Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Make Meridian RBAC permission coverage, permission-code alignment, built-in role sets, token snapshots, and the permission matrix document executable contracts.

**Architecture:** Add Spring MVC handler-mapping contract tests in `meridian-server`, use MySQL Testcontainers and Flyway seed data to compare code and database permissions, and generate a checked-in permission matrix document from the same contract model.

**Tech Stack:** Java 17, Spring Boot 4.1, Spring Security, Spring MVC, MyBatis-Plus, Flyway, MySQL Testcontainers, JUnit 5, AssertJ.

**Spec:** `docs/superpowers/specs/2026-12-18-rbac-contract-hardening-design.md`

## Global Constraints

- Do not modify any file under `frontend/`.
- Do not change API contracts.
- Do not change database schema.
- Do not add a new permission model.
- Do not introduce role inheritance, `sys_permission`, or a policy engine.
- Use TDD: contract tests must fail or be intentionally red before implementation when applicable.
- Preserve all existing tests.
- Commit each completed task.

---

## Task 1: RBAC endpoint and permission-code contract

**Files:**
- Create: `backend/meridian-server/src/test/java/com/meridian/server/rbac/RbacContractIntegrationTests.java`
- Create: `backend/meridian-server/src/test/java/com/meridian/server/rbac/RbacEndpointContract.java`
- Create: `backend/meridian-server/src/test/java/com/meridian/server/rbac/RbacEndpointCategory.java`

**Interfaces:**
- Produces a reusable test model for handler method, HTTP method, path, category, and permission code.
- Produces exact public and personal endpoint allowlists.

**Steps:**

- [ ] Create the test model and endpoint categories.
- [ ] Add a test that enumerates all handler methods under `com.meridian.modules`.
- [ ] Assert public and personal endpoints match the explicit allowlists.
- [ ] Assert every other handler has `@PreAuthorize`.
- [ ] Extract and validate permission codes.
- [ ] Query active `sys_menu` permissions.
- [ ] Assert controller permission set equals menu permission set.
- [ ] Run the focused test and verify it passes against the current code.

**Verification:**

```bash
cd backend
./mvnw -pl meridian-server -Dtest='RbacContractIntegrationTests' -DfailIfNoTests=false test
```

**Commit:**

```bash
git add backend/meridian-server/src/test/java/com/meridian/server/rbac
git commit -m "test(rbac): enforce endpoint permission contract"
```

---

## Task 2: Built-in role and token snapshot contract

**Files:**
- Create: `backend/meridian-server/src/test/java/com/meridian/server/rbac/RbacRoleContractIntegrationTests.java`
- Modify: `backend/meridian-server/src/test/java/com/meridian/server/rbac/RbacContractIntegrationTests.java` only if shared helpers need extraction.

**Interfaces:**
- Produces exact built-in role permission assertions.
- Produces JWT authorities snapshot assertions.

**Steps:**

- [ ] Query permissions for `USER`, `SYSTEM_ADMIN`, and `SUPER_ADMIN`.
- [ ] Assert `USER` and `SYSTEM_ADMIN` receive their exact seeded permission sets.
- [ ] Assert `SUPER_ADMIN` receives every active permission.
- [ ] Login as a seeded ordinary user and decode the access token.
- [ ] Assert token authorities equal the user’s current role and permission authorities.
- [ ] Change the user’s role assignment in the test transaction or fixture.
- [ ] Assert the already issued token authorities remain unchanged.
- [ ] Refresh the token.
- [ ] Assert the refreshed token authorities reflect the new role assignment.
- [ ] Run the focused test.

**Verification:**

```bash
cd backend
./mvnw -pl meridian-server -Dtest='RbacRoleContractIntegrationTests' -DfailIfNoTests=false test
```

**Commit:**

```bash
git add backend/meridian-server/src/test/java/com/meridian/server/rbac
git commit -m "test(rbac): pin role and token authority contracts"
```

---

## Task 3: Permission matrix document contract

**Files:**
- Create: `backend/meridian-server/src/test/java/com/meridian/server/rbac/RbacPermissionMatrixDocumentTests.java`
- Create: `docs/rbac-permission-matrix.md`
- Optional Create: `scripts/update-rbac-permission-matrix.sh`

**Interfaces:**
- Produces a generated Markdown permission matrix.
- Produces an automated check that the checked-in document is current.
- Supports regeneration with `-DupdateRbacMatrix=true`.

**Steps:**

- [ ] Build the API matrix from handler mapping and extracted permission codes.
- [ ] Build built-in role sections from database permission sets.
- [ ] Render a deterministic Markdown document.
- [ ] Write the document to `docs/rbac-permission-matrix.md` when `-DupdateRbacMatrix=true`.
- [ ] Otherwise compare the checked-in document exactly to the rendered matrix.
- [ ] Run the test in comparison mode.
- [ ] Run the test in update mode once to create the document.
- [ ] Re-run comparison mode.
- [ ] Add the optional update script if useful.

**Verification:**

```bash
cd backend
./mvnw -pl meridian-server -Dtest='RbacPermissionMatrixDocumentTests' -DfailIfNoTests=false test
```

**Commit:**

```bash
git add backend/meridian-server/src/test/java/com/meridian/server/rbac docs/rbac-permission-matrix.md scripts/update-rbac-permission-matrix.sh
git commit -m "docs(rbac): generate permission contract matrix"
```

---

## Task 4: Documentation and final verification

**Files:**
- Modify: `docs/authorization.md`
- Modify: `docs/backend-architecture.md`
- Modify: `README.md` only if a short RBAC matrix link is useful.

**Steps:**

- [ ] Document the endpoint categories.
- [ ] Document the permission contract rules.
- [ ] Link the permission matrix.
- [ ] Document the matrix update command.
- [ ] Run all focused RBAC tests.
- [ ] Run architecture tests.
- [ ] Run full backend verification.
- [ ] Verify frontend is unchanged.
- [ ] Commit documentation and final verification evidence.

**Verification:**

```bash
cd backend
./mvnw -pl meridian-server -Dtest='RbacContractIntegrationTests,RbacRoleContractIntegrationTests,RbacPermissionMatrixDocumentTests' -DfailIfNoTests=false test
./mvnw -pl meridian-server -Dtest='BackendArchitectureTests,SystemFeaturePackageTests' -DfailIfNoTests=false test
./mvnw verify
cd ..
git diff --name-only 442c24f..HEAD -- frontend
```

Expected frontend diff output:

```text
(empty)
```

**Commit:**

```bash
git add docs README.md
git commit -m "docs(rbac): document executable permission contracts"
```

---

## Final Acceptance Checklist

- [ ] Public, personal, and RBAC-protected endpoint categories are explicit.
- [ ] All RBAC-protected handlers have `@PreAuthorize`.
- [ ] Controller permission set equals active menu permission set.
- [ ] Built-in role permission sets are pinned.
- [ ] `SUPER_ADMIN` receives all active permissions.
- [ ] Token authorities snapshot and refresh semantics are pinned.
- [ ] Permission matrix is generated and checked.
- [ ] Documentation is updated.
- [ ] Full backend verification passes.
- [ ] No frontend file changed.
- [ ] No API contract or schema change occurred.
