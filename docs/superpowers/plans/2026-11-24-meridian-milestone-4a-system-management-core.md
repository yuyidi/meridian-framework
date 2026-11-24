# Meridian Framework Milestone 4A: System Management Core Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Implement the core system-management MVP for users, roles, menus, and organizations, including protected CRUD, authorization assignment, professional workbench pages, and full backend/frontend verification.

**Architecture:** Backend CRUD stays in `meridian-module-system`, reusing the existing RBAC entities/mappers and adding transactional services plus controllers. Frontend management pages replace the Milestone 3 placeholders and share PageHeader, DataToolbar, DataTable, StatusBadge, ConfirmDialog, and FormDrawer primitives. A V4 migration is required only to add the missing `system:user:reset-password` action permission; V3 already seeds the system pages and other action permissions.

**Tech Stack:** Java 17, Spring Boot 4.1.3, MyBatis-Plus 3.5.17, MySQL 8, Flyway, Spring Security, Vue 3, TypeScript, Pinia, Vue Router, Tailwind CSS, Vitest.

**Spec:** `docs/superpowers/specs/2026-11-22-meridian-framework-design.md`

## Global Constraints

- Repository/product remains Meridian Framework.
- Maven groupId remains `com.meridian`.
- Java base package remains `com.meridian`.
- API prefix remains `/api`.
- Java compilation level remains 17.
- TypeScript remains strict.
- Success response code is numeric `0`; error codes remain stable strings.
- Backend permission checks are authoritative; frontend hiding is UX only.
- IDs crossing API boundaries remain strings.
- User list email and phone remain masked.
- `SUPER_ADMIN` cannot be deleted, disabled, or removed from its own account.
- Only a current `SUPER_ADMIN` can add or remove `SUPER_ADMIN` for another user.
- Organization deletion is blocked when children or active users exist.
- Menu deletion is blocked when children or role assignments exist.
- Role deletion is blocked for built-in roles or assigned users.
- User deletion is blocked for self, built-in admin, and `SUPER_ADMIN` targets unless actor is `SUPER_ADMIN`.
- Full backend verification is `cd backend && ./mvnw verify`.
- Full frontend verification is `cd frontend && pnpm test && pnpm typecheck && pnpm build`.
- Every task must leave `git diff --check` clean.
- Every task ends with a Git commit.

## Scope Boundary

Milestone 4A implements:

```text
Organization CRUD
Role CRUD + role-menu assignment
Menu CRUD
User CRUD + role assignment + status + reset password
Shared frontend management components
User/Role/Menu/Organization management pages
Backend MySQL integration tests
Frontend page tests
Route replacement from placeholder pages
Documentation and full verification
```

Milestone 4B will implement:

```text
System configuration page/API
Login-log page
Operation-log page/API query
Personal profile edit
Password change
Durable Playwright suite
```

## API Contracts

### Organizations

```text
GET    /api/system/orgs
POST   /api/system/orgs
PUT    /api/system/orgs/{id}
DELETE /api/system/orgs/{id}
```

`GET` data:

```json
[
  {
    "id": "1",
    "parentId": null,
    "name": "Meridian",
    "path": "/1/",
    "sort": 1,
    "status": 1,
    "children": []
  }
]
```

Create/update request:

```json
{
  "parentId": null,
  "name": "Meridian",
  "sort": 1,
  "status": 1,
  "remark": "Root organization"
}
```

### Menus

```text
GET    /api/system/menus
POST   /api/system/menus
PUT    /api/system/menus/{id}
DELETE /api/system/menus/{id}
```

`GET` returns a management tree containing every field needed by the editor.

Create/update request:

```json
{
  "parentId": 100,
  "name": "用户管理",
  "type": 2,
  "routePath": "/system/users",
  "componentKey": "system/users/index",
  "permission": "system:user:list",
  "icon": null,
  "sort": 101,
  "visible": true,
  "status": 1,
  "remark": null
}
```

### Roles

```text
GET    /api/system/roles
POST   /api/system/roles
PUT    /api/system/roles/{id}
DELETE /api/system/roles/{id}
GET    /api/system/roles/{id}/menus
PUT    /api/system/roles/{id}/menus
```

Role response:

```json
{
  "id": "2",
  "name": "普通用户",
  "code": "USER",
  "description": "Basic signed-in user",
  "status": 1,
  "createdAt": "2026-11-23T00:00:00"
}
```

### Users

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

User detail response:

```json
{
  "id": "1",
  "username": "admin",
  "nickname": "System Administrator",
  "email": "a***@example.com",
  "phone": "138****5678",
  "orgId": "1",
  "orgName": "Meridian",
  "status": 1,
  "roleIds": ["1"],
  "roleNames": ["SUPER_ADMIN"],
  "lastLoginAt": null,
  "createdAt": "2026-11-23T00:00:00",
  "remark": null
}
```

User create request:

```json
{
  "username": "new.user",
  "nickname": "New User",
  "password": "initial-strong-password",
  "email": "new.user@example.com",
  "phone": "13800005678",
  "orgId": "1",
  "roleIds": ["2"],
  "status": 1,
  "remark": null
}
```

User update request omits `username` and `password`.

Status request:

```json
{
  "status": 0
}
```

Reset-password request:

```json
{
  "password": "new-strong-password"
}
```

---

## File Structure

### Database

```text
backend/meridian-server/src/main/resources/db/migration/V4__add_user_reset_password_permission.sql
```

### Backend

```text
backend/modules/meridian-module-system/src/main/java/com/meridian/modules/system/
├── dto/
│   ├── MenuCreateRequest.java
│   ├── MenuDetailResponse.java
│   ├── MenuUpdateRequest.java
│   ├── OrgCreateRequest.java
│   ├── OrgDetailResponse.java
│   ├── OrgTreeResponse.java
│   ├── OrgUpdateRequest.java
│   ├── RoleCreateRequest.java
│   ├── RoleDetailResponse.java
│   ├── RoleUpdateRequest.java
│   ├── UserCreateRequest.java
│   ├── UserDetailResponse.java
│   ├── UserResetPasswordRequest.java
│   ├── UserStatusRequest.java
│   └── UserUpdateRequest.java
├── entity/
│   └── SysOrgEntity.java
├── mapper/
│   └── SysOrgMapper.java
├── service/
│   ├── SystemMenuAdminService.java
│   ├── SystemOrganizationService.java
│   ├── SystemRoleAdminService.java
│   └── SystemUserAdminService.java
└── web/
    ├── MenuAdminController.java
    ├── OrganizationController.java
    ├── RoleController.java
    └── UserAdminController.java
```

### Frontend

```text
frontend/src/api/system/
├── menu.ts
├── org.ts
├── role.ts
├── user.ts
└── types.ts

frontend/src/components/business/
├── ConfirmDialog.vue
├── DataToolbar.vue
├── DataTable.vue
├── FormDrawer.vue
├── PageHeader.vue
├── PaginationBar.vue
└── StatusBadge.vue

frontend/src/modules/system/
├── MenuManagementPage.vue
├── OrganizationManagementPage.vue
├── RoleManagementPage.vue
└── UserManagementPage.vue

frontend/src/router/route-components.ts
```

---

### Task 0: V4 Permission Seed

**Files:**
- Create: `backend/meridian-server/src/main/resources/db/migration/V4__add_user_reset_password_permission.sql`

**Interfaces:**
- Produces action permission `system:user:reset-password` under menu `101`.
- Uses fixed menu ID `114` and role-link IDs `2023` and `1000 + 114`.

- [ ] **Step 1: Create migration**

```sql
INSERT INTO sys_menu(id, parent_id, name, type, route_path, component_key, permission, icon, sort, visible, status)
VALUES (114, 101, '重置用户密码', 3, NULL, NULL, 'system:user:reset-password', NULL, 114, 1, 1);

INSERT IGNORE INTO sys_role_menu(id, role_id, menu_id) VALUES (2023, 3, 114);
INSERT IGNORE INTO sys_role_menu(id, role_id, menu_id) VALUES (1114, 1, 114);
```

- [ ] **Step 2: Verify migration and permission**

Extend `RbacAuthorizationIntegrationTests` expected permission set with `system:user:reset-password` and run:

```bash
cd backend && ./mvnw -pl meridian-server -Dtest=RbacAuthorizationIntegrationTests -am test
```

- [ ] **Step 3: Commit**

```bash
git add backend/meridian-server
git commit -m "feat: seed Meridian user reset password permission"
```

---

### Task 1: Organization Backend CRUD

**Files:**
- Create: `SysOrgEntity.java`
- Create: `SysOrgMapper.java`
- Create: organization DTOs
- Create: `SystemOrganizationService.java`
- Create: `OrganizationController.java`
- Test: `SystemOrganizationServiceTest.java`

**Interfaces:**
- Produces `List<OrgTreeResponse> listTree()`
- Produces `OrgDetailResponse create(OrgCreateRequest request)`
- Produces `OrgDetailResponse update(Long id, OrgUpdateRequest request)`
- Produces `void delete(Long id)`

- [ ] **Step 1: Write failing service tests**

Required cases:

```text
1. tree conversion nests children and sorts by sort then numeric id
2. create validates parent exists and active
3. create rejects duplicate name under same parent
4. create computes path as parentPath + id + /
5. update rejects moving an organization under itself or descendant
6. update rebuilds descendant paths in a transaction
7. delete rejects built-in root organization id 1
8. delete rejects active children
9. delete rejects active users
10. logical delete succeeds for unused custom organization
```

Example test:

```java
@Test
void deleteRejectsActiveChildren() {
    Mockito.when(orgMapper.selectByParentId(2L)).thenReturn(List.of(child));

    assertThatThrownBy(() -> service.delete(2L))
            .isInstanceOf(BusinessException.class)
            .hasMessageContaining("Organization has child records");
}
```

- [ ] **Step 2: Implement entity and mapper**

Entity fields:

```text
id, parentId, name, path, sort, createdBy, createdAt,
updatedBy, updatedAt, status, remark, deleted
```

Mapper methods:

```java
List<SysOrgEntity> selectAll();

@Select("SELECT * FROM sys_org WHERE parent_id = #{parentId} AND deleted = 0")
List<SysOrgEntity> selectByParentId(Long parentId);

@Select("SELECT COUNT(*) FROM sys_user WHERE org_id = #{orgId} AND deleted = 0 AND status = 1")
long countActiveUsers(Long orgId);
```

- [ ] **Step 3: Implement DTOs**

```java
public record OrgTreeResponse(
        String id,
        String parentId,
        String name,
        String path,
        Integer sort,
        Integer status,
        List<OrgTreeResponse> children
) {}
```

```java
public record OrgCreateRequest(
        @NotBlank String name,
        Long parentId,
        @NotNull Integer sort,
        @NotNull Integer status,
        String remark
) {}
```

```java
public record OrgUpdateRequest(
        @NotBlank String name,
        Long parentId,
        @NotNull Integer sort,
        @NotNull Integer status,
        String remark
) {}
```

```java
public record OrgDetailResponse(
        String id,
        String parentId,
        String name,
        String path,
        Integer sort,
        Integer status,
        String remark
) {}
```

- [ ] **Step 4: Implement service**

Rules:

- parent `null` means root; otherwise parent must exist, be active, and not deleted;
- name is unique among non-deleted siblings;
- path uses `/` separators;
- moving a node under itself/descendant is rejected;
- descendant paths are rebuilt in `TransactionTemplate`;
- delete is logical;
- built-in root id `1` cannot be deleted.

- [ ] **Step 5: Implement controller**

```java
@RestController
@RequestMapping("/api/system")
public class OrganizationController {
    @GetMapping("/orgs")
    @RequirePermission("system:org:list")
    public Result<List<OrgTreeResponse>> list()

    @PostMapping("/orgs")
    @RequirePermission("system:org:create")
    public Result<OrgDetailResponse> create(@Valid @RequestBody OrgCreateRequest request)

    @PutMapping("/orgs/{id}")
    @RequirePermission("system:org:update")
    public Result<OrgDetailResponse> update(@PathVariable Long id, @Valid @RequestBody OrgUpdateRequest request)

    @DeleteMapping("/orgs/{id}")
    @RequirePermission("system:org:delete")
    public Result<Void> delete(@PathVariable Long id)
}
```

- [ ] **Step 6: Verify focused tests**

```bash
cd backend && ./mvnw -pl modules/meridian-module-system test
git diff --check
```

- [ ] **Step 7: Commit**

```bash
git add backend/modules/meridian-module-system
git commit -m "feat: add Meridian organization management"
```

---

### Task 2: Menu Backend CRUD

**Files:**
- Create menu DTOs
- Create: `SystemMenuAdminService.java`
- Modify: `MenuAdminController.java`
- Modify: `SysMenuMapper.java` and `SystemMenuService.java` only where management tree needs detail
- Test: `SystemMenuAdminServiceTest.java`

**Interfaces:**
- Produces `List<MenuDetailResponse> listManagementTree()`
- Produces `MenuDetailResponse create(MenuCreateRequest request)`
- Produces `MenuDetailResponse update(Long id, MenuUpdateRequest request)`
- Produces `void delete(Long id)`

- [ ] **Step 1: Write failing tests**

Required cases:

```text
1. management tree includes directories, menus, buttons, and invisible records
2. create validates parent exists and active
3. create rejects duplicate routePath when non-null
4. create rejects duplicate permission when non-null
5. create rejects routePath on type 1 or type 3
6. create rejects permission on type 1
7. componentKey required for type 2
8. permission uses three-segment validator
9. update rejects moving menu under itself/descendant
10. update rebuilds no paths but validates unique route/permission
11. delete rejects children
12. delete rejects role assignments
13. delete logically deletes unused custom menu
```

- [ ] **Step 2: Implement DTOs**

```java
public record MenuDetailResponse(
        String id,
        String parentId,
        String name,
        Integer type,
        String routePath,
        String componentKey,
        String permission,
        String icon,
        Integer sort,
        Boolean visible,
        Integer status,
        String remark,
        List<MenuDetailResponse> children
) {}
```

```java
public record MenuCreateRequest(
        @NotBlank String name,
        @NotNull Integer type,
        Long parentId,
        String routePath,
        String componentKey,
        String permission,
        String icon,
        @NotNull Integer sort,
        @NotNull Boolean visible,
        @NotNull Integer status,
        String remark
) {}
```

`MenuUpdateRequest` has the same fields.

- [ ] **Step 3: Implement mapper queries**

Add:

```java
@Select("SELECT COUNT(*) FROM sys_menu WHERE route_path = #{routePath} AND deleted = 0 AND id <> #{excludingId}")
long countDuplicateRoutePath(String routePath, Long excludingId);

@Select("SELECT COUNT(*) FROM sys_menu WHERE permission = #{permission} AND deleted = 0 AND id <> #{excludingId}")
long countDuplicatePermission(String permission, Long excludingId);

@Select("SELECT COUNT(*) FROM sys_menu WHERE parent_id = #{menuId} AND deleted = 0")
long countChildren(Long menuId);

@Select("SELECT COUNT(*) FROM sys_role_menu WHERE menu_id = #{menuId}")
long countRoleAssignments(Long menuId);
```

- [ ] **Step 4: Implement service**

Rules:

- type must be 1, 2, or 3;
- type 1 cannot have routePath or componentKey;
- type 2 must have unique routePath and componentKey;
- type 3 must have permission and cannot have routePath/componentKey;
- permission must pass `PermissionCodeValidator`;
- parent cannot be self/descendant;
- logical delete only after child/role checks.

- [ ] **Step 5: Extend controller**

```java
@PostMapping("/menus")
@RequirePermission("system:menu:create")
public Result<MenuDetailResponse> create(@Valid @RequestBody MenuCreateRequest request)

@PutMapping("/menus/{id}")
@RequirePermission("system:menu:update")
public Result<MenuDetailResponse> update(@PathVariable Long id, @Valid @RequestBody MenuUpdateRequest request)

@DeleteMapping("/menus/{id}")
@RequirePermission("system:menu:delete")
public Result<Void> delete(@PathVariable Long id)
```

- [ ] **Step 6: Verify**

```bash
cd backend && ./mvnw -pl modules/meridian-module-system test
git diff --check
```

- [ ] **Step 7: Commit**

```bash
git add backend/modules/meridian-module-system
git commit -m "feat: add Meridian menu management"
```

---

### Task 3: Role Backend CRUD

**Files:**
- Create role DTOs
- Create: `SystemRoleAdminService.java`
- Modify: `RoleController.java`
- Modify: `SysRoleMapper.java`
- Test: `SystemRoleAdminServiceTest.java`

**Interfaces:**
- Produces `List<RoleDetailResponse> listRoles()`
- Produces `RoleDetailResponse create(RoleCreateRequest request)`
- Produces `RoleDetailResponse update(Long id, RoleUpdateRequest request)`
- Produces `void delete(Long id)`

- [ ] **Step 1: Write failing tests**

Required cases:

```text
1. create validates unique role code
2. create rejects malformed role code
3. built-in roles SUPER_ADMIN, SYSTEM_ADMIN, USER cannot be deleted
4. update can change name/description/status but not code
5. update rejects disabling a role assigned to active users
6. delete rejects role assigned to users
7. delete cleans role-menu links transactionally
8. SUPER_ADMIN role update/delete is rejected
```

- [ ] **Step 2: Implement DTOs**

```java
public record RoleDetailResponse(
        String id,
        String name,
        String code,
        String description,
        Integer status,
        LocalDateTime createdAt
) {}
```

```java
public record RoleCreateRequest(
        @NotBlank String name,
        @NotBlank @Pattern(regexp = "^[A-Z][A-Z0-9_]{1,63}$") String code,
        String description,
        @NotNull Integer status
) {}
```

```java
public record RoleUpdateRequest(
        @NotBlank String name,
        String description,
        @NotNull Integer status
) {}
```

- [ ] **Step 3: Implement mapper checks**

```java
@Select("SELECT COUNT(*) FROM sys_role WHERE code = #{code} AND deleted = 0 AND id <> #{excludingId}")
long countDuplicateCode(String code, Long excludingId);

@Select("SELECT COUNT(*) FROM sys_user_role ur JOIN sys_user u ON u.id = ur.user_id WHERE ur.role_id = #{roleId} AND u.deleted = 0 AND u.status = 1")
long countActiveAssignedUsers(Long roleId);

@Delete("DELETE FROM sys_role_menu WHERE role_id = #{roleId}")
int deleteMenuLinks(Long roleId);
```

- [ ] **Step 4: Implement service/controller**

Controller additions:

```java
@PostMapping("/roles")
@RequirePermission("system:role:create")
public Result<RoleDetailResponse> create(@Valid @RequestBody RoleCreateRequest request)

@PutMapping("/roles/{id}")
@RequirePermission("system:role:update")
public Result<RoleDetailResponse> update(@PathVariable Long id, @Valid @RequestBody RoleUpdateRequest request)

@DeleteMapping("/roles/{id}")
@RequirePermission("system:role:delete")
public Result<Void> delete(@PathVariable Long id)
```

- [ ] **Step 5: Verify**

```bash
cd backend && ./mvnw -pl modules/meridian-module-system test
git diff --check
```

- [ ] **Step 6: Commit**

```bash
git add backend/modules/meridian-module-system
git commit -m "feat: add Meridian role management"
```

---

### Task 4: User Backend CRUD

**Files:**
- Create user DTOs
- Modify: `SystemUserAdminService.java`
- Modify: `UserAdminController.java`
- Modify: `SysUserMapper.java`
- Test: extend `SystemUserAdminServiceTest.java`

**Interfaces:**
- Produces `UserDetailResponse detail(Long userId)`
- Produces `UserDetailResponse create(UserCreateRequest request)`
- Produces `UserDetailResponse update(Long userId, UserUpdateRequest request)`
- Produces `void delete(Long userId)`
- Produces `void changeStatus(Long userId, UserStatusRequest request)`
- Produces `void resetPassword(Long userId, UserResetPasswordRequest request)`

- [ ] **Step 1: Write failing tests**

Required cases:

```text
1. detail maps masked email/phone, org, roles, timestamps
2. create validates unique username
3. create validates active org and roles
4. create hashes password with BCrypt and saves roles transactionally
5. update can change profile/org/roles but not username/password
6. update retains role set transactionally
7. status cannot disable self
8. status cannot disable built-in admin or SUPER_ADMIN unless actor is SUPER_ADMIN
9. delete cannot target self
10. delete cannot target built-in admin
11. ordinary admin cannot delete SUPER_ADMIN
12. reset password validates strength and hashes password
13. reset password rejects built-in admin target for ordinary admin
```

- [ ] **Step 2: Implement DTOs**

```java
public record UserDetailResponse(
        String id,
        String username,
        String nickname,
        String email,
        String phone,
        String orgId,
        String orgName,
        Integer status,
        List<String> roleIds,
        List<String> roleNames,
        LocalDateTime lastLoginAt,
        LocalDateTime createdAt,
        String remark
) {}
```

```java
public record UserCreateRequest(
        @NotBlank @Pattern(regexp = "^[a-zA-Z0-9_.-]{3,64}$") String username,
        @NotBlank String nickname,
        @NotBlank @Size(min = 8, max = 72) String password,
        @Email String email,
        @Pattern(regexp = "^$|\\+?[0-9]{5,20}$") String phone,
        @NotNull String orgId,
        @NotEmpty Set<String> roleIds,
        @NotNull Integer status,
        String remark
) {}
```

```java
public record UserUpdateRequest(
        @NotBlank String nickname,
        @Email String email,
        @Pattern(regexp = "^$|\\+?[0-9]{5,20}$") String phone,
        @NotNull String orgId,
        @NotEmpty Set<String> roleIds,
        String remark
) {}
```

```java
public record UserStatusRequest(@NotNull Integer status) {}

public record UserResetPasswordRequest(
        @NotBlank @Size(min = 8, max = 72) String password
) {}
```

- [ ] **Step 3: Implement mapper support**

Add queries needed for org name, role names, and duplicate username.

- [ ] **Step 4: Implement service**

Rules:

- actor identity comes from `SecurityContextHolder`;
- password cannot equal username;
- create/update role transitions use existing `SUPER_ADMIN` protections;
- email/phone masks remain at response boundary;
- user status/delete protect self and built-in admin;
- password reset uses `PasswordEncoder`;
- logical delete removes authorization through existing active-user filtering.

- [ ] **Step 5: Extend controller**

```java
@GetMapping("/users/{id}")
@RequirePermission("system:user:list")
public Result<UserDetailResponse> detail(@PathVariable Long id)

@PostMapping("/users")
@RequirePermission("system:user:create")
public Result<UserDetailResponse> create(@Valid @RequestBody UserCreateRequest request)

@PutMapping("/users/{id}")
@RequirePermission("system:user:update")
public Result<UserDetailResponse> update(@PathVariable Long id, @Valid @RequestBody UserUpdateRequest request)

@DeleteMapping("/users/{id}")
@RequirePermission("system:user:delete")
public Result<Void> delete(@PathVariable Long id)

@PatchMapping("/users/{id}/status")
@RequirePermission("system:user:update")
public Result<Void> changeStatus(@PathVariable Long id, @Valid @RequestBody UserStatusRequest request)

@PatchMapping("/users/{id}/password")
@RequirePermission("system:user:reset-password")
public Result<Void> resetPassword(@PathVariable Long id, @Valid @RequestBody UserResetPasswordRequest request)
```

- [ ] **Step 6: Verify**

```bash
cd backend && ./mvnw -pl modules/meridian-module-system test
git diff --check
```

- [ ] **Step 7: Commit**

```bash
git add backend/modules/meridian-module-system
git commit -m "feat: add Meridian user management"
```

---

### Task 5: Backend System Management Integration Tests

**Files:**
- Create: `backend/meridian-server/src/test/java/com/meridian/server/SystemManagementIntegrationTests.java`

**Interfaces:**
- Consumes real MySQL/Flyway and all four CRUD controllers.
- Produces proof of protected CRUD and authorization.

- [ ] **Step 1: Write integration scenario**

One MySQL-backed test class must cover:

```text
1. unauthorized role API returns 403
2. create/read/update/delete custom organization
3. organization delete blocked with active child/user
4. create/read/update/delete custom menu
5. menu delete blocked with child or role link
6. create/read/update/delete custom role
7. role delete blocked when assigned
8. create/read/update/delete custom user
9. user status/delete protected
10. reset password changes hash and allows login
11. user list masks email/phone
12. role-menu assignment remains transactional
13. all successful responses use exact Result fields
```

Use the existing initial admin and JDBC/API fixtures. Do not put real passwords in source.

- [ ] **Step 2: Verify full backend**

```bash
cd backend && ./mvnw verify
```

- [ ] **Step 3: Commit**

```bash
git add backend/meridian-server
git commit -m "test: verify Meridian system management core"
```

---

### Task 6: Shared Workbench Management Components

**Files:**
- Create: `PageHeader.vue`
- Create: `DataToolbar.vue`
- Create: `DataTable.vue`
- Create: `PaginationBar.vue`
- Create: `StatusBadge.vue`
- Create: `ConfirmDialog.vue`
- Create: `FormDrawer.vue`
- Test: one test per component

**Interfaces:**
- `PageHeader` props: `title: string`, `description?: string`
- `DataToolbar` props: `search: string`, `loading: boolean`, `placeholder: string`
- `DataTable` props: `columns: DataTableColumn[]`, `rows: Record<string, unknown>[]`, `loading`, `error`, `empty`
- `PaginationBar` props: `page`, `size`, `total`, emits `update:page`
- `StatusBadge` props: `status: number`
- `ConfirmDialog` props: `open`, `title`, `description`, `confirmText`, `danger`
- `FormDrawer` props: `open`, `title`, `saving`

- [ ] **Step 1: Write failing component tests**

Required cases:

```text
PageHeader renders title/description/action slot
DataToolbar emits search input and supports primary action slot
DataTable renders columns, rows, loading, empty, and error states
PaginationBar disables previous/next correctly and emits page
StatusBadge renders enabled/disabled labels
ConfirmDialog emits confirm/cancel and blocks body scroll while open
FormDrawer emits close and renders footer/saving state
```

- [ ] **Step 2: Implement components**

Use existing Tailwind tokens and professional workbar styles. Do not add another UI library.

- [ ] **Step 3: Verify**

```bash
cd frontend && pnpm test && pnpm typecheck
```

- [ ] **Step 4: Commit**

```bash
git add frontend/src/components
git commit -m "feat: add Meridian management UI primitives"
```

---

### Task 7: Frontend System API Layer

**Files:**
- Create: `frontend/src/api/system/types.ts`
- Create: `frontend/src/api/system/org.ts`
- Create: `frontend/src/api/system/menu.ts`
- Create: `frontend/src/api/system/role.ts`
- Create: `frontend/src/api/system/user.ts`
- Test: API tests for each module

**Interfaces:**
- Produces typed functions matching all Task 1-4 API contracts.
- Uses shared `http` and `unwrapRequiredResult`.

- [ ] **Step 1: Write failing API tests**

Mock `./http` and assert paths, methods, bodies, and unwrapped responses.

- [ ] **Step 2: Implement types and functions**

Represent all IDs as strings. Date fields use `string | null`.

- [ ] **Step 3: Verify**

```bash
cd frontend && pnpm test && pnpm typecheck
```

- [ ] **Step 4: Commit**

```bash
git add frontend/src/api
git commit -m "feat: add Meridian system management API clients"
```

---

### Task 8: User Management Page

**Files:**
- Create: `frontend/src/modules/system/UserManagementPage.vue`
- Test: `UserManagementPage.test.ts`

**Interfaces:**
- Consumes user/role/org APIs and shared components.
- Produces management UX for list, create, edit, assign roles, reset password, enable/disable, delete.

- [ ] **Step 1: Write failing page tests**

Required cases:

```text
renders masked users in DataTable
search updates page request
create drawer submits valid request and refreshes list
edit drawer omits username/password
role assignment uses multi-select
status action confirms before submit
reset password validates strength
delete confirms and refreshes
API error renders inline message without alert()
permission-gated actions are hidden for view-only users
```

- [ ] **Step 2: Implement page**

Structure:

```text
PageHeader
DataToolbar
DataTable
PaginationBar
FormDrawer for create/edit
FormDrawer for role assignment
ConfirmDialog for status/reset/delete
```

- [ ] **Step 3: Verify**

```bash
cd frontend && pnpm test && pnpm typecheck
```

- [ ] **Step 4: Commit**

```bash
git add frontend/src/modules/system
git commit -m "feat: add Meridian user management page"
```

---

### Task 9: Role Management Page

**Files:**
- Create: `frontend/src/modules/system/RoleManagementPage.vue`
- Test: `RoleManagementPage.test.ts`

**Interfaces:**
- Consumes role/menu APIs.
- Produces role CRUD and menu authorization assignment.

- [ ] **Step 1: Write failing tests**

Required cases:

```text
renders role list
create validates code format
update cannot edit code
menu tree selection includes parent closure
assignment submits normalized selected IDs
delete confirm blocked for built-in roles
permission-gated actions hide correctly
```

- [ ] **Step 2: Implement page**

Use DataTable plus FormDrawer. Menu authorization uses a recursive checkbox tree.

- [ ] **Step 3: Verify**

```bash
cd frontend && pnpm test && pnpm typecheck
```

- [ ] **Step 4: Commit**

```bash
git add frontend/src/modules/system
git commit -m "feat: add Meridian role management page"
```

---

### Task 10: Menu Management Page

**Files:**
- Create: `frontend/src/modules/system/MenuManagementPage.vue`
- Test: `MenuManagementPage.test.ts`

**Interfaces:**
- Consumes menu API.
- Produces tree CRUD for directory/menu/button records.

- [ ] **Step 1: Write failing tests**

Required cases:

```text
renders tree with indentation and type labels
create validates fields by type
type 2 requires routePath and componentKey
type 3 requires permission and hides route/component fields
type 1 hides route/component/permission
update preserves id/parent constraints
delete confirmation and refresh
built-in/assigned delete errors render inline
```

- [ ] **Step 2: Implement page**

Use tree rows rather than generic flat table. Row actions are permission-gated.

- [ ] **Step 3: Verify**

```bash
cd frontend && pnpm test && pnpm typecheck
```

- [ ] **Step 4: Commit**

```bash
git add frontend/src/modules/system
git commit -m "feat: add Meridian menu management page"
```

---

### Task 11: Organization Management Page

**Files:**
- Create: `frontend/src/modules/system/OrganizationManagementPage.vue`
- Test: `OrganizationManagementPage.test.ts`

**Interfaces:**
- Consumes organization API.
- Produces tree CRUD with protected delete and status behavior.

- [ ] **Step 1: Write failing tests**

Required cases:

```text
renders tree and status
create validates parent/name
update moves only to valid parent
delete confirmation and backend protection error
permission-gated actions
```

- [ ] **Step 2: Implement page**

Use tree layout and FormDrawer. Do not implement drag-and-drop.

- [ ] **Step 3: Verify**

```bash
cd frontend && pnpm test && pnpm typecheck
```

- [ ] **Step 4: Commit**

```bash
git add frontend/src/modules/system
git commit -m "feat: add Meridian organization management page"
```

---

### Task 12: Route Replacement and Navigation Integration

**Files:**
- Modify: `frontend/src/router/route-components.ts`
- Delete or stop referencing: `SystemPlaceholderPage.vue`
- Test: `route-components.test.ts` and `guards.test.ts`

**Interfaces:**
- Maps these component keys to real pages:

```text
system/users/index  -> UserManagementPage
system/roles/index  -> RoleManagementPage
system/menus/index  -> MenuManagementPage
system/orgs/index   -> OrganizationManagementPage
```

- [ ] **Step 1: Write failing route tests**

Assert all four mappings resolve to real page components and no mapping uses `SystemPlaceholderPage`.

- [ ] **Step 2: Implement mapping**

```typescript
authorizationComponentMap.set('system/users/index', markRaw(UserManagementPage));
authorizationComponentMap.set('system/roles/index', markRaw(RoleManagementPage));
authorizationComponentMap.set('system/menus/index', markRaw(MenuManagementPage));
authorizationComponentMap.set('system/orgs/index', markRaw(OrganizationManagementPage));
```

- [ ] **Step 3: Verify full frontend**

```bash
cd frontend && pnpm test && pnpm typecheck && pnpm build
```

- [ ] **Step 4: Commit**

```bash
git add frontend/src
git commit -m "feat: connect Meridian system management routes"
```

---

### Task 13: Documentation and Full Verification

**Files:**
- Modify: `README.md`
- Create: `docs/system-management.md`
- Modify: `docs/superpowers/specs/2026-11-22-meridian-framework-design.md` only for 4A/4B split clarification

**Interfaces:**
- Produces documentation and final green verification.

- [ ] **Step 1: Write documentation**

Cover:

```text
organization rules
role rules
menu rules
user rules
permission-gated actions
PII masking
built-in record protection
API contracts
Milestone 4B remaining scope
```

- [ ] **Step 2: Run full verification**

```bash
docker compose config --quiet
cd backend && ./mvnw verify
cd ../frontend && pnpm install --frozen-lockfile && pnpm test && pnpm typecheck && pnpm build
cd .. && git diff --check
git status --short
```

- [ ] **Step 3: Manual browser smoke**

Using a local initial admin:

```text
login
open /system/users
create/edit/search/disable/reset-password/delete a test user
open /system/roles
create/edit/assign menus/delete a test role
open /system/menus
create/edit/delete a test menu
open /system/orgs
create/edit/delete a test organization
logout
```

Use a temporary ignored Playwright Core runner if the durable Playwright suite is still Milestone 4B.

- [ ] **Step 4: Commit**

```bash
git add README.md docs
git commit -m "docs: document Meridian system management core"
```

---

## Milestone 4A Acceptance Checklist

- [ ] Organization CRUD works with protected delete.
- [ ] Role CRUD works with built-in/assignment protections.
- [ ] Menu CRUD validates type-specific fields and protected delete.
- [ ] User CRUD works with role assignment and protected status/delete.
- [ ] User list masks email and phone.
- [ ] Role-menu assignment still adds ancestors and remains transactional.
- [ ] User-role assignment retains SUPER_ADMIN protections.
- [ ] Backend integration tests cover protected CRUD and authorization.
- [ ] Shared PageHeader/DataToolbar/DataTable/Pagination/Status/Confirm/FormDrawer components exist.
- [ ] User management page implements list/create/edit/status/reset/delete.
- [ ] Role management page implements CRUD and menu authorization.
- [ ] Menu management page implements tree CRUD and type rules.
- [ ] Organization management page implements tree CRUD.
- [ ] Dynamic routes map all four pages to real components.
- [ ] Full backend verification passes.
- [ ] Full frontend verification passes.
- [ ] Documentation is complete.
- [ ] Final Git tree is clean.

## Self-Review Result

- This plan intentionally splits Milestone 4 into 4A core management and 4B configuration/logs/profile to keep each plan independently executable.
- V4 adds only the missing reset-password action permission; all other pages and action permissions already exist in V3.
- Backend tasks reuse existing entities and authorization APIs instead of redesigning RBAC.
- Frontend tasks use existing Tailwind tokens and shadcn-vue-compatible primitives instead of introducing another UI library.
- Protected deletion and built-in role/user rules are explicit to avoid accidental lockout.
