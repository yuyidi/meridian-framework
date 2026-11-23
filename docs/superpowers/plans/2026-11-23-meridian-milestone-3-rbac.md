# Meridian Framework Milestone 3: RBAC Authorization Closure Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Complete the authorization loop so super administrators receive all menus, ordinary users receive only granted menus and permissions, unauthorized APIs return 403, unauthorized frontend routes redirect to 403, and permission-controlled buttons hide or disable themselves.

**Architecture:** The backend hardens JWT/resource-server validation and authority namespaces, exposes minimal RBAC administration APIs for role-menu and user-role assignment, and verifies authorization through real MySQL integration tests. The frontend derives navigation and routes from `/api/me/menus`, checks route metadata against `/api/me/permissions`, and provides a reusable permission control for actions. Full CRUD management pages remain in Milestone 4.

**Tech Stack:** Java 17, Spring Boot 4.1.3, Spring Security 7, OAuth2 Resource Server JWT, MyBatis-Plus 3.5.17, MySQL 8, Flyway, Vue 3, TypeScript, Pinia, Vue Router, Tailwind CSS, Vitest.

**Spec:** `docs/superpowers/specs/2026-11-22-meridian-framework-design.md`

## Global Constraints

- Repository/product remains Meridian Framework.
- Maven groupId remains `com.meridian`.
- Java base package remains `com.meridian`.
- API prefix remains `/api`.
- Java compilation level remains 17.
- TypeScript remains strict.
- Success response code is numeric `0`; error codes remain stable strings.
- Access Token is a Bearer JWT and stays in memory.
- Refresh Token remains an HttpOnly cookie and is never exposed to frontend code.
- JWT contains no roles or permissions.
- Active user, roles, and permissions are loaded from MySQL for each authenticated request.
- Disabled or deleted users cannot authenticate or continue using an Access Token.
- Frontend permission checks are UX only; the backend is the security boundary.
- Full system management CRUD pages are Milestone 4 and must not be implemented in this plan.
- Every task must leave `git diff --check` clean.
- Every task ends with a Git commit.
- Full backend verification is `cd backend && ./mvnw verify`.
- Full frontend verification is `cd frontend && pnpm test && pnpm typecheck && pnpm build`.

## Scope Boundary

This plan implements original Milestone 3 only:

```text
1. RBAC permission seed data
2. Role-menu assignment API
3. User-role assignment API
4. Role/menu listing APIs needed by assignment flows
5. Backend permission enforcement and integration tests
6. Frontend dynamic navigation/routes
7. Route-level 403 behavior
8. Button/action permission component
```

Not in this plan:

```text
Full user CRUD UI
Full role CRUD UI
Full menu CRUD UI
Organization CRUD UI
System configuration UI
Login-log and operation-log UI
Personal profile editing UI
Playwright browser suite
```

Those belong to Milestone 4 or a later test-hardening milestone.

## API Contract

### GET /api/system/roles

Permission:

```text
system:role:list
```

Response data:

```json
[
  {
    "id": "1",
    "name": "超级管理员",
    "code": "SUPER_ADMIN",
    "status": 1
  }
]
```

Returns all non-deleted roles. In this milestone it is an assignment selector API, not a full management page API.

### GET /api/system/menus

Permission:

```text
system:menu:list
```

Returns the full enabled menu administration tree, including invisible navigation records and button permissions.

### GET /api/system/roles/{roleId}/menus

Permission:

```text
system:role:assign-menu
```

Response data:

```json
{
  "roleId": "2",
  "menuIds": ["1", "2", "3"]
}
```

### PUT /api/system/roles/{roleId}/menus

Permission:

```text
system:role:assign-menu
```

Request:

```json
{
  "menuIds": ["1", "2", "3", "100", "101"]
}
```

Rules:

- role must exist and not be deleted;
- menu IDs must exist, be enabled, and not be deleted;
- missing ancestors are added automatically;
- replacement is transactional;
- `SUPER_ADMIN` menu assignment is rejected because super administrators derive all permissions and menus from role code.

### GET /api/system/users

Permission:

```text
system:user:list
```

Query:

```text
page=1
size=20
keyword=xxx
status=1
```

Response data uses the existing `PageResult` shape. This endpoint exists to select users for role assignment; advanced filters and full management behavior remain Milestone 4.

### GET /api/system/users/{userId}/roles

Permission:

```text
system:user:assign-role
```

Response data:

```json
{
  "userId": "123",
  "roleIds": ["2"]
}
```

### PUT /api/system/users/{userId}/roles

Permission:

```text
system:user:assign-role
```

Request:

```json
{
  "roleIds": ["2", "3"]
}
```

Rules:

- target user must exist and not be deleted;
- roles must exist and be enabled;
- only a current `SUPER_ADMIN` may grant `SUPER_ADMIN`;
- a user cannot remove their own `SUPER_ADMIN` role;
- replacement is transactional.

---

## File Structure

### Backend

```text
backend/platform/meridian-platform-security/
├── src/main/java/com/meridian/platform/security/
│   ├── config/MeridianSecurityConfig.java        # Modify: expose validated decoder, CORS integration stays intact
│   ├── jwt/JwtTokenService.java                  # Modify: public decoder with issuer/token_use validation
│   ├── jwt/MeridianJwtConverter.java             # Modify: malformed claim mapping
│   ├── permission/PermissionAuthorizationAspect.java # Modify: typed authority prefixes
│   └── user/ActiveUserFilter.java                # Modify: typed role/permission authorities and syntax validation
└── src/test/java/com/meridian/platform/security/
    ├── jwt/JwtTokenServiceTest.java
    ├── config/MeridianSecurityConfigTest.java
    └── permission/PermissionAuthorizationAspectTest.java

backend/modules/meridian-module-system/
├── src/main/java/com/meridian/modules/system/
│   ├── dto/
│   │   ├── RoleSummaryResponse.java
│   │   ├── RoleMenuResponse.java
│   │   ├── RoleMenuAssignRequest.java
│   │   ├── UserPageRequest.java
│   │   ├── UserPageResponse.java
│   │   ├── UserRolesResponse.java
│   │   └── UserRoleAssignRequest.java
│   ├── mapper/
│   │   ├── SysMenuMapper.java                    # Modify: administration tree and ancestor helpers
│   │   ├── SysRoleMapper.java                    # Modify: enabled selector and code lookup
│   │   ├── SysRoleMenuMapper.java               # Modify: replace-by-role and ancestor inserts
│   │   ├── SysUserMapper.java                    # Modify: user page query
│   │   └── SysUserRoleMapper.java               # Modify: replace-by-user and role existence checks
│   ├── service/
│   │   ├── SystemMenuService.java               # Modify: all-menu administration tree and ancestor closure
│   │   ├── SystemRoleService.java               # Create: role selector and role-menu assignment
│   │   ├── SystemUserAdminService.java          # Create: user selector and user-role assignment
│   │   └── SystemPermissionService.java         # Modify: strict role/permission syntax validation
│   └── web/
│       ├── RoleController.java                   # Create
│       ├── MenuAdminController.java             # Create
│       └── UserAdminController.java             # Create

backend/meridian-server/src/main/resources/db/migration/
└── V3__init_rbac_menus.sql                      # Create

backend/meridian-server/src/test/java/com/meridian/server/
└── RbacAuthorizationIntegrationTests.java        # Create
```

### Frontend

```text
frontend/src/
├── api/
│   └── types.ts                                  # Modify: route/action permission types stay existing where possible
├── components/business/
│   ├── AppMenu.vue                               # Create
│   └── PermissionControl.vue                    # Create
├── modules/
│   ├── dashboard/WorkbenchPage.vue             # Unchanged except authorization-related copy if needed
│   ├── profile/ProfilePage.vue                  # Create: minimal current-user page with permission-gated action
│   └── system/SystemPlaceholderPage.vue         # Create: Milestone 4 replacement target
├── router/
│   ├── guards.ts                                 # Modify: route permission + dynamic route registration
│   ├── index.ts                                  # Modify: app shell/static error routes
│   └── route-components.ts                      # Create: local component-key map
├── stores/
│   └── permission-store.ts                      # Modify: hasPermission/superadmin and route registration
├── layouts/AppShell.vue                         # Modify: render authorization menus
└── pages/
    ├── ForbiddenPage.vue                         # Create
    └── NotFoundPage.vue                          # Create
```

---

### Task 1: JWT Validation and Authority Namespace Hardening

**Files:**
- Modify: `backend/platform/meridian-platform-security/src/main/java/com/meridian/platform/security/jwt/JwtTokenService.java`
- Modify: `backend/platform/meridian-platform-security/src/main/java/com/meridian/platform/security/config/MeridianSecurityConfig.java`
- Modify: `backend/platform/meridian-platform-security/src/main/java/com/meridian/platform/security/jwt/MeridianJwtConverter.java`
- Modify: `backend/platform/meridian-platform-security/src/main/java/com/meridian/platform/security/user/ActiveUserFilter.java`
- Modify: `backend/platform/meridian-platform-security/src/main/java/com/meridian/platform/security/permission/PermissionAuthorizationAspect.java`
- Test: existing security tests plus focused new cases

**Interfaces:**
- Consumes `JwtProperties`, `NimbusJwtDecoder`, `ActiveUserFilter`.
- Produces:
  - `JwtTokenService.jwtDecoder(): JwtDecoder`
  - authority prefixes `ROLE_` and `PERMISSION_`
  - permission syntax `^[a-z][a-z0-9-]*(:[a-z][a-z0-9-]*){2}$`
  - role syntax `^[A-Z][A-Z0-9_]{1,63}$`

- [ ] **Step 1: Add failing JWT validation tests**

Add tests to `JwtTokenServiceTest`:

```java
@Test
void decoderRejectsWrongIssuer() {
    JwtTokenService service = new JwtTokenService(properties);
    JwtTokenService.IssuedToken token = service.issueAccessToken(1L, "admin");
    String foreignToken = tokenWithSameSignatureButIssuer("https://foreign.example");

    assertThatThrownBy(() -> service.parseAccessJwt(foreignToken))
            .isInstanceOf(JwtValidationException.class);
}

@Test
void decoderRejectsRefreshUseClaim() {
    JwtTokenService service = new JwtTokenService(properties);
    String refreshToken = tokenWithSameSignatureButTokenUse("refresh");

    assertThatThrownBy(() -> service.parseAccessJwt(refreshToken))
            .isInstanceOf(JwtValidationException.class);
}
```

Use a test helper that signs with the same key but changes only the specified claim. Do not weaken signature verification.

- [ ] **Step 2: Add failing authority tests**

Extend `ActiveUserFilter` / `PermissionAuthorizationAspect` tests to prove:

```text
role SUPER_ADMIN -> ROLE_SUPER_ADMIN
permission system:user:list -> PERMISSION_system:user:list
plain ROLE_SUPER_ADMIN permission string is not accepted as a role
malformed permission code is rejected
```

- [ ] **Step 3: Implement validator**

In `JwtTokenService`, build one decoder with:

```java
OAuth2TokenValidator<Jwt> validator = jwt -> {
    Collection<OAuth2Error> errors = new ArrayList<>();
    if (!properties.issuer().equals(jwt.getClaimAsString("iss"))) {
        errors.add(new OAuth2Error("invalid_token", "Issuer does not match", "https://tools.ietf.org/html/rfc6750#section-3.1"));
    }
    if (!"access".equals(jwt.getClaimAsString("token_use"))) {
        errors.add(new OAuth2Error("invalid_token", "Token is not an access token", "https://tools.ietf.org/html/rfc6750#section-3.1"));
    }
    return errors.isEmpty()
            ? OAuth2TokenValidatorResult.success()
            : OAuth2TokenValidatorResult.failure(errors);
};

NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(key)
        .macAlgorithm(MacAlgorithm.HS256)
        .build();
decoder.setJwtValidator(validator);
```

Expose the same decoder through `jwtDecoder()` and use it for both direct parse and resource-server configuration.

- [ ] **Step 4: Implement typed authorities**

`ActiveUserFilter` must produce:

```java
new SimpleGrantedAuthority("ROLE_" + normalizedRoleCode)
new SimpleGrantedAuthority("PERMISSION_" + permissionCode)
```

Reject invalid values before adding authorities.

`PermissionAuthorizationAspect` must accept only:

```text
ROLE_SUPER_ADMIN
PERMISSION_<required permission>
```

- [ ] **Step 5: Verify security module**

Run:

```bash
cd backend && ./mvnw -pl platform/meridian-platform-security test
```

Expected: all focused and existing security tests pass.

- [ ] **Step 6: Commit**

```bash
git add backend/platform/meridian-platform-security
git commit -m "fix: harden Meridian JWT and authority validation"
```

---

### Task 2: V3 RBAC Menu Seed and Super-Admin Menu Closure

**Files:**
- Create: `backend/meridian-server/src/main/resources/db/migration/V3__init_rbac_menus.sql`
- Modify: `backend/modules/meridian-module-system/src/main/java/com/meridian/modules/system/service/SystemMenuService.java`
- Modify: `backend/modules/meridian-module-system/src/main/java/com/meridian/modules/system/service/SystemPermissionService.java`
- Test: `SystemMenuServiceTest.java`
- Test: `SystemPermissionServiceTest.java`

**Interfaces:**
- Produces fixed menu IDs:
  - profile update button `4`
  - system directory `100`
  - users menu `101`
  - roles menu `102`
  - menus menu `103`
  - orgs menu `104`
  - action buttons `110-149`
- Produces `SystemMenuService.loadAdministrationTree(): List<MenuNode>`
- Produces super-admin all-menu behavior independent of `sys_role_menu`.

- [ ] **Step 1: Write failing menu tests**

Add tests proving:

```text
super admin loadMenuTree receives all visible enabled navigation menus even without role-menu links
normal user loadMenuTree still uses selectUserMenus
loadAdministrationTree includes directories, menus, invisible records, and button records
```

- [ ] **Step 2: Create V3 migration**

Use deterministic IDs and include the complete SQL:

```sql
UPDATE sys_menu
SET component_key = 'dashboard/workbench'
WHERE id = 1 AND component_key IS NULL;

UPDATE sys_menu
SET component_key = 'profile/index'
WHERE id = 2 AND component_key IS NULL;

INSERT INTO sys_menu(id, parent_id, name, type, route_path, component_key, permission, icon, sort, visible, status)
VALUES (4, 2, '更新个人资料', 3, NULL, NULL, 'profile:self:update', NULL, 2, 1, 1);

INSERT INTO sys_menu(id, parent_id, name, type, route_path, component_key, permission, icon, sort, visible, status)
VALUES (100, NULL, '系统管理', 1, '/system', NULL, NULL, NULL, 100, 1, 1);

INSERT INTO sys_menu(id, parent_id, name, type, route_path, component_key, permission, icon, sort, visible, status)
VALUES
  (101, 100, '用户管理', 2, '/system/users', 'system/users/index', 'system:user:list', NULL, 101, 1, 1),
  (102, 100, '角色管理', 2, '/system/roles', 'system/roles/index', 'system:role:list', NULL, 102, 1, 1),
  (103, 100, '菜单管理', 2, '/system/menus', 'system/menus/index', 'system:menu:list', NULL, 103, 1, 1),
  (104, 100, '组织管理', 2, '/system/orgs', 'system/orgs/index', 'system:org:list', NULL, 104, 1, 1);

INSERT INTO sys_menu(id, parent_id, name, type, route_path, component_key, permission, icon, sort, visible, status)
VALUES
  (110, 101, '创建用户', 3, NULL, NULL, 'system:user:create', NULL, 110, 1, 1),
  (111, 101, '更新用户', 3, NULL, NULL, 'system:user:update', NULL, 111, 1, 1),
  (112, 101, '删除用户', 3, NULL, NULL, 'system:user:delete', NULL, 112, 1, 1),
  (113, 101, '分配用户角色', 3, NULL, NULL, 'system:user:assign-role', NULL, 113, 1, 1),
  (120, 102, '创建角色', 3, NULL, NULL, 'system:role:create', NULL, 120, 1, 1),
  (121, 102, '更新角色', 3, NULL, NULL, 'system:role:update', NULL, 121, 1, 1),
  (122, 102, '删除角色', 3, NULL, NULL, 'system:role:delete', NULL, 122, 1, 1),
  (123, 102, '分配角色菜单', 3, NULL, NULL, 'system:role:assign-menu', NULL, 123, 1, 1),
  (130, 103, '创建菜单', 3, NULL, NULL, 'system:menu:create', NULL, 130, 1, 1),
  (131, 103, '更新菜单', 3, NULL, NULL, 'system:menu:update', NULL, 131, 1, 1),
  (132, 103, '删除菜单', 3, NULL, NULL, 'system:menu:delete', NULL, 132, 1, 1),
  (140, 104, '创建组织', 3, NULL, NULL, 'system:org:create', NULL, 140, 1, 1),
  (141, 104, '更新组织', 3, NULL, NULL, 'system:org:update', NULL, 141, 1, 1),
  (142, 104, '删除组织', 3, NULL, NULL, 'system:org:delete', NULL, 142, 1, 1);

INSERT INTO sys_role(id, name, code, description, status)
VALUES (3, '系统管理员', 'SYSTEM_ADMIN', 'System administration role', 1);

INSERT IGNORE INTO sys_role_menu(id, role_id, menu_id)
SELECT 1000 + menu.id, 1, menu.id
FROM sys_menu menu
WHERE menu.deleted = 0;

INSERT INTO sys_role_menu(id, role_id, menu_id)
VALUES
  (2000, 3, 1), (2001, 3, 2), (2002, 3, 3), (2003, 3, 4),
  (2004, 3, 100), (2005, 3, 101), (2006, 3, 102),
  (2007, 3, 103), (2008, 3, 104),
  (2009, 3, 110), (2010, 3, 111), (2011, 3, 112),
  (2012, 3, 113), (2013, 3, 120), (2014, 3, 121),
  (2015, 3, 122), (2016, 3, 123), (2017, 3, 130),
  (2018, 3, 131), (2019, 3, 132), (2020, 3, 140),
  (2021, 3, 141), (2022, 3, 142);
```

- [ ] **Step 3: Implement all-menu queries**

Add to `SysMenuMapper`:

```java
@Select("""
        SELECT * FROM sys_menu
        WHERE deleted = 0 AND status = 1 AND visible = 1
        ORDER BY sort, id
        """)
List<SysMenuEntity> selectVisibleNavigationMenus();

@Select("""
        SELECT * FROM sys_menu
        WHERE deleted = 0 AND status = 1
        ORDER BY sort, id
        """)
List<SysMenuEntity> selectAdministrationMenus();
```

Modify `SystemMenuService` to accept `SystemPermissionService` and identify super admins internally. `CurrentUserController` continues calling `loadMenuTree(userId)` without a boolean flag. Inside `loadFlatMenus`, use `selectVisibleNavigationMenus()` for super admins and `selectUserMenus(userId)` for ordinary users. `loadAdministrationTree()` always uses `selectAdministrationMenus()` and includes directories, menus, buttons, and invisible navigation records.

- [ ] **Step 4: Verify module tests**

Run:

```bash
cd backend && ./mvnw -pl modules/meridian-module-system test
```

- [ ] **Step 5: Commit**

```bash
git add backend
git commit -m "feat: seed Meridian RBAC navigation"
```

---

### Task 3: Role and Menu Administration Selector APIs

**Files:**
- Create DTO files under `backend/modules/meridian-module-system/src/main/java/com/meridian/modules/system/dto/`
- Create: `backend/modules/meridian-module-system/src/main/java/com/meridian/modules/system/service/SystemRoleService.java`
- Create: `backend/modules/meridian-module-system/src/main/java/com/meridian/modules/system/web/RoleController.java`
- Create: `backend/modules/meridian-module-system/src/main/java/com/meridian/modules/system/web/MenuAdminController.java`
- Modify mappers/services as needed
- Test: `SystemRoleServiceTest.java`

**Interfaces:**
- Produces `listRoles(): List<RoleSummaryResponse>`
- Produces `listAdministrationMenus(): List<MenuNode>`
- Produces `getRoleMenus(Long roleId): RoleMenuResponse`
- Produces `assignRoleMenus(Long roleId, Set<Long> menuIds)`

- [ ] **Step 1: Write failing role service tests**

Cover:

```text
role selector excludes deleted/disabled roles
assignment rejects missing/deleted role
assignment rejects SUPER_ADMIN modification
assignment rejects missing/deleted/disabled menu
assignment adds missing ancestors
assignment replaces old links transactionally
duplicate input menu IDs are normalized
```

- [ ] **Step 2: Implement DTOs**

```java
public record RoleSummaryResponse(
        String id,
        String name,
        String code,
        Integer status
) {}
```

```java
public record RoleMenuResponse(
        String roleId,
        List<String> menuIds
) {}
```

```java
public record RoleMenuAssignRequest(
        @NotEmpty Set<String> menuIds
) {}
```

Use string IDs at API boundaries.

- [ ] **Step 3: Implement ancestor closure and replacement**

Mapper additions:

```java
@Select("""
        SELECT id FROM sys_menu
        WHERE deleted = 0 AND status = 1 AND visible = 1
        """)
List<Long> selectNavigationMenuIds();

@Delete("DELETE FROM sys_role_menu WHERE role_id = #{roleId}")
int deleteByRoleId(Long roleId);

@Insert("INSERT INTO sys_role_menu(id, role_id, menu_id) VALUES (#{id}, #{roleId}, #{menuId})")
int insertAssignedMenu(@Param("id") Long id, @Param("roleId") Long roleId, @Param("menuId") Long menuId);
```

Use `IdWorker.getId()` for new link IDs. Traverse `parent_id` to add ancestors. Run delete/insert in `TransactionTemplate`.

- [ ] **Step 4: Implement controllers**

`RoleController`:

```java
@GetMapping("/roles")
@RequirePermission("system:role:list")
public Result<List<RoleSummaryResponse>> listRoles()

@GetMapping("/roles/{roleId}/menus")
@RequirePermission("system:role:assign-menu")
public Result<RoleMenuResponse> getRoleMenus(@PathVariable Long roleId)

@PutMapping("/roles/{roleId}/menus")
@RequirePermission("system:role:assign-menu")
public Result<Void> assignRoleMenus(
        @PathVariable Long roleId,
        @Valid @RequestBody RoleMenuAssignRequest request
)
```

`MenuAdminController`:

```java
@GetMapping("/menus")
@RequirePermission("system:menu:list")
public Result<List<MenuNode>> listAdministrationMenus()
```

- [ ] **Step 5: Verify focused module tests**

Run:

```bash
cd backend && ./mvnw -pl modules/meridian-module-system test
```

- [ ] **Step 6: Commit**

```bash
git add backend/modules/meridian-module-system
git commit -m "feat: add Meridian role menu assignment APIs"
```

---

### Task 4: User Selector and User-Role Assignment API

**Files:**
- Create: `SystemUserAdminService.java`
- Create: `UserAdminController.java`
- Create user DTO files
- Modify user/role mappers
- Test: `SystemUserAdminServiceTest.java`

**Interfaces:**
- Produces `pageUsers(UserPageRequest): PageResult<UserPageResponse>`
- Produces `getUserRoles(Long userId): UserRolesResponse`
- Produces `assignUserRoles(Long userId, Set<Long> roleIds)`

- [ ] **Step 1: Write failing user-role tests**

Cover:

```text
user page maps IDs to strings and filters keyword/status
assignment rejects missing/deleted target user
assignment rejects missing/disabled roles
only SUPER_ADMIN can grant SUPER_ADMIN
user cannot remove own SUPER_ADMIN role
assignment replaces links transactionally
duplicate role IDs are normalized
```

- [ ] **Step 2: Implement DTOs**

```java
public record UserPageRequest(
        String keyword,
        Integer status,
        Long page,
        Long size
) {
    public long normalizedPage() { return page == null || page < 1 ? 1 : page; }
    public long normalizedSize() { return size == null || size < 1 ? 20 : Math.min(size, 200); }
}
```

```java
public record UserPageResponse(
        String id,
        String username,
        String nickname,
        String email,
        String phone,
        String orgId,
        Integer status,
        LocalDateTime createdAt
) {}
```

```java
public record UserRolesResponse(
        String userId,
        List<String> roleIds
) {}
```

```java
public record UserRoleAssignRequest(
        @NotEmpty Set<String> roleIds
) {}
```

- [ ] **Step 3: Implement assignment rules**

Read current principal from `SecurityContextHolder`. Use `SystemPermissionService.isSuperAdmin(currentUserId)`.

Mapper additions:

```java
@Delete("DELETE FROM sys_user_role WHERE user_id = #{userId}")
int deleteByUserId(Long userId);

@Insert("INSERT INTO sys_user_role(id, user_id, role_id) VALUES (#{id}, #{userId}, #{roleId})")
int insertAssignedRole(@Param("id") Long id, @Param("userId") Long userId, @Param("roleId") Long roleId);
```

Use `TransactionTemplate`.

- [ ] **Step 4: Implement controller**

```java
@GetMapping("/users")
@RequirePermission("system:user:list")
public Result<PageResult<UserPageResponse>> pageUsers(UserPageRequest request)

@GetMapping("/users/{userId}/roles")
@RequirePermission("system:user:assign-role")
public Result<UserRolesResponse> getUserRoles(@PathVariable Long userId)

@PutMapping("/users/{userId}/roles")
@RequirePermission("system:user:assign-role")
public Result<Void> assignUserRoles(
        @PathVariable Long userId,
        @Valid @RequestBody UserRoleAssignRequest request
)
```

- [ ] **Step 5: Verify module tests**

Run:

```bash
cd backend && ./mvnw -pl modules/meridian-module-system test
```

- [ ] **Step 6: Commit**

```bash
git add backend/modules/meridian-module-system
git commit -m "feat: add Meridian user role assignment APIs"
```

---

### Task 5: Backend RBAC Integration Tests

**Files:**
- Create: `backend/meridian-server/src/test/java/com/meridian/server/RbacAuthorizationIntegrationTests.java`
- Modify test configuration only if needed

**Interfaces:**
- Consumes MySQL Testcontainers, Flyway V1-V3, initial admin, RBAC APIs.
- Produces proof of all Milestone 3 backend acceptance rules.

- [ ] **Step 1: Write integration test scenario**

One MySQL-backed Spring test must verify:

```text
1. super admin sees workbench, profile, and all system navigation menus
2. super admin permissions include every seeded action permission
3. unauthenticated /api/system/roles returns unified 401
4. authenticated role list without system:role:list returns 403
5. role menu assignment succeeds for a newly created role
6. missing ancestor is automatically included
7. user role assignment succeeds
8. ordinary user sees only authorized menus
9. ordinary user permissions contain only granted action permissions
10. unauthorized API returns 403
11. disabled user’s valid access token is rejected
```

Use JDBC fixtures for a new ordinary user and role; use APIs for assignments. Never put a real password in source.

- [ ] **Step 2: Assert exact response contracts**

At minimum assert:

```json
{
  "code": 0,
  "message": "success",
  "data": {}
}
```

For 401/403:

```json
{
  "code": "AUTH_1002|AUTH_1003",
  "message": "...",
  "data": null
}
```

- [ ] **Step 3: Run full backend verification**

```bash
cd backend && ./mvnw verify
```

- [ ] **Step 4: Commit**

```bash
git add backend/meridian-server
git commit -m "test: verify Meridian RBAC authorization closure"
```

---

### Task 6: Frontend Permission Utilities and API Types

**Files:**
- Modify: `frontend/src/api/types.ts`
- Modify: `frontend/src/stores/permission-store.ts`
- Test: `frontend/src/stores/permission-store.test.ts`

**Interfaces:**
- Produces `hasPermission(permission: string): boolean`
- Produces `isSuperAdmin: boolean`
- Produces `visibleNavigationMenus: MenuNode[]`

- [ ] **Step 1: Write failing store tests**

Cover:

```text
superadmin has any permission
ordinary user has only loaded permission
role codes drive superadmin state
visibleNavigationMenus excludes type=3 and visible=false
clear resets authorization flags
```

- [ ] **Step 2: Implement store API**

Add computed state:

```typescript
const isSuperAdmin = computed(() => roleCodes.value.includes('SUPER_ADMIN'));

function hasPermission(permission: string): boolean {
  return isSuperAdmin.value || permissions.value.includes(permission);
}

function filterNavigationNodes(nodes: MenuNode[]): MenuNode[] {
  return nodes
    .filter((menu) => menu.visible && menu.type !== 3)
    .map((menu) => ({ ...menu, children: filterNavigationNodes(menu.children) }));
}

const visibleNavigationMenus = computed(() => filterNavigationMenus(menus.value));
```

Return all three members from the Pinia store.

- [ ] **Step 3: Verify frontend tests**

```bash
cd frontend && pnpm test -- src/stores/permission-store.test.ts
```

- [ ] **Step 4: Commit**

```bash
git add frontend/src/stores frontend/src/api/types.ts
git commit -m "feat: add Meridian frontend permission checks"
```

---

### Task 7: Dynamic Routes, Navigation, 403/404 Pages

**Files:**
- Create: `frontend/src/router/route-components.ts`
- Create: `frontend/src/components/business/AppMenu.vue`
- Create: `frontend/src/modules/profile/ProfilePage.vue`
- Create: `frontend/src/modules/system/SystemPlaceholderPage.vue`
- Create: `frontend/src/pages/ForbiddenPage.vue`
- Create: `frontend/src/pages/NotFoundPage.vue`
- Modify: `frontend/src/router/index.ts`
- Modify: `frontend/src/router/guards.ts`
- Modify: `frontend/src/layouts/AppShell.vue`
- Test: `frontend/src/router/guards.test.ts`

**Interfaces:**
- Produces local component map keys:
  - `dashboard/workbench`
  - `profile/index`
  - `system/users/index`
  - `system/roles/index`
  - `system/menus/index`
  - `system/orgs/index`
- Produces `registerAuthorizationRoutes(router): boolean`
- Produces route metadata `permission: string`.

- [ ] **Step 1: Write failing route tests**

Cover:

```text
component key maps to local component and unknown key falls back
dynamic route registration is idempotent
directory records do not become routes
button records do not become routes
route without permission is allowed
route with missing permission redirects /403
known authorization path omitted from a user's dynamic routes redirects /403 rather than 404
unknown unlisted path still matches 404
menu link uses visible navigation tree
direct navigation after routes register matches actual component
```

- [ ] **Step 2: Implement component map**

```typescript
import { markRaw, type Component } from 'vue';
import WorkbenchPage from '@/modules/dashboard/WorkbenchPage.vue';
import ProfilePage from '@/modules/profile/ProfilePage.vue';
import SystemPlaceholderPage from '@/modules/system/SystemPlaceholderPage.vue';

export const authorizationComponentMap = new Map<string, Component>([
  ['dashboard/workbench', markRaw(WorkbenchPage)],
  ['profile/index', markRaw(ProfilePage)],
  ['system/users/index', markRaw(SystemPlaceholderPage)],
  ['system/roles/index', markRaw(SystemPlaceholderPage)],
  ['system/menus/index', markRaw(SystemPlaceholderPage)],
  ['system/orgs/index', markRaw(SystemPlaceholderPage)],
]);

export function resolveAuthorizationComponent(componentKey: string | null): Component {
  return (componentKey && authorizationComponentMap.get(componentKey))
    ?? WorkbenchPage;
}

export const knownAuthorizationRoutePaths = new Set<string>([
  '/',
  '/profile',
  '/system/users',
  '/system/roles',
  '/system/menus',
  '/system/orgs',
]);
```

- [ ] **Step 3: Implement dynamic route registration**

Traverse visible menu records. For `type === 2`, add:

```typescript
router.addRoute('app', {
  path: menu.routePath,
  name: `authorization-${menu.id}`,
  component: resolveAuthorizationComponent(menu.componentKey),
  meta: {
    permission: menu.permission ?? null,
    title: menu.name,
  },
});
```

Track registered route names in a module-level `Set<string>`. Return whether new routes were registered. If new routes were added during the current navigation, return the same full path so Vue Router rematches.

Authorization route omission must be distinguishable from an unknown path:

```typescript
const isCatchAll = to.matched.length === 1 && to.name === 'not-found';
if (isCatchAll && knownAuthorizationRoutePaths.has(to.path)) {
  return { path: '/403' };
}
```

Unknown paths not present in `knownAuthorizationRoutePaths` remain on the 404 catch-all route.

- [ ] **Step 4: Implement route permission guard**

After authorization data loads:

```typescript
const requiredPermission = to.meta.permission;
if (typeof requiredPermission === 'string'
    && !permissions.hasPermission(requiredPermission)) {
  return { path: '/403' };
}
```

Static routes:

```text
/login
/403
/:pathMatch(.*)*
```

The app shell route is named `app` and starts with the dynamic workbench route registered from menus.

- [ ] **Step 5: Implement AppMenu and AppShell**

`AppMenu.vue` renders a one-level-for-now professional workbench navigation from `visibleNavigationMenus`, including nested children through recursion. It uses `RouterLink`, exact active styling for `/`, and non-exact active styling for other paths.

`AppShell.vue` replaces the hard-coded workbench link with `<AppMenu />`.

- [ ] **Step 6: Create pages**

`ProfilePage.vue` shows profile information from `useUserStore`.

`SystemPlaceholderPage.vue` states that full management UI arrives in Milestone 4 and displays the current route title.

`ForbiddenPage.vue` and `NotFoundPage.vue` use the professional workbench style and provide a return-to-workbench action.

- [ ] **Step 7: Verify frontend**

```bash
cd frontend && pnpm test && pnpm typecheck && pnpm build
```

- [ ] **Step 8: Commit**

```bash
git add frontend/src
git commit -m "feat: add Meridian dynamic authorization routes"
```

---

### Task 8: Permission-Controlled Action Component

**Files:**
- Create: `frontend/src/components/business/PermissionControl.vue`
- Modify: `frontend/src/modules/profile/ProfilePage.vue`
- Test: `frontend/src/components/business/PermissionControl.test.ts`
- Test: `frontend/src/modules/profile/ProfilePage.test.ts` if not already created

**Interfaces:**
- Produces props:

```typescript
permission: string
disabled?: boolean
as?: 'button' | 'link'
to?: string
```

- [ ] **Step 1: Write failing tests**

Cover:

```text
renders slot when permission exists
does not render slot when permission is missing
superadmin renders slot
disabled renders disabled button but keeps content visible
unknown permission does not render
```

- [ ] **Step 2: Implement component**

Use `usePermissionStore().hasPermission(permission)`. Render a slot wrapper without inventing a second button component. For `as === 'link'`, render `RouterLink`; otherwise render a native button and pass `$attrs` safely.

- [ ] **Step 3: Use it on ProfilePage**

Add:

```vue
<PermissionControl permission="profile:self:update">
  <Button variant="outline">编辑资料</Button>
</PermissionControl>
```

For a superadmin this is visible. For ordinary users with only `profile:view`, it is hidden.

- [ ] **Step 4: Verify frontend**

```bash
cd frontend && pnpm test && pnpm typecheck && pnpm build
```

- [ ] **Step 5: Commit**

```bash
git add frontend/src
git commit -m "feat: add Meridian permission action control"
```

---

### Task 9: Documentation and Full Verification

**Files:**
- Modify: `README.md`
- Modify: `docs/authentication.md` only if authorization wording needs correction
- Create: `docs/authorization.md`
- Modify: `docs/superpowers/specs/2026-11-22-meridian-framework-design.md` only if implementation introduces an authoritative clarification

**Interfaces:**
- Produces RBAC documentation and final green verification.

- [ ] **Step 1: Write authorization documentation**

`docs/authorization.md` must cover:

```text
role → menu → permission model
SUPER_ADMIN special behavior
normal user authorization flow
permission naming format
frontend route permission behavior
button permission behavior
backend permission boundary
role-menu assignment API
user-role assignment API
disabled/deleted user behavior
Milestone 4 management UI boundary
```

- [ ] **Step 2: Run full verification**

```bash
docker compose config --quiet
cd backend && ./mvnw verify
cd ../frontend && pnpm install --frozen-lockfile && pnpm test && pnpm typecheck && pnpm build
cd .. && git diff --check
git status --short
```

Expected:

```text
backend all modules SUCCESS
frontend all tests/typecheck/build pass
whitespace clean
tracked tree clean
```

- [ ] **Step 3: Manual authorization smoke test**

After setting local initial-admin values:

```text
1. start MySQL/backend/frontend
2. login as initial admin
3. confirm system navigation appears
4. visit /system/users and see Milestone 4 placeholder
5. visit /profile and see permission-gated edit action
6. direct visit /403 works
7. logout
```

Ordinary-user UI can be verified through integration/unit tests in this milestone; creating a full ordinary-user management form is Milestone 4.

- [ ] **Step 4: Commit documentation**

```bash
git add README.md docs
git commit -m "docs: document Meridian RBAC authorization"
```

---

## Milestone 3 Acceptance Checklist

- [ ] V3 migration creates system navigation and action permissions.
- [ ] `SYSTEM_ADMIN` role is seeded.
- [ ] `SUPER_ADMIN` receives all visible navigation menus.
- [ ] `SUPER_ADMIN` receives all seeded action permissions.
- [ ] Ordinary user receives only role-authorized menus.
- [ ] Ordinary user receives only role-authorized permissions.
- [ ] Unauthorized authenticated API returns unified 403.
- [ ] Unauthorized frontend route redirects `/403`.
- [ ] Authorized action button renders when permission exists.
- [ ] Unauthorized action button is hidden or disabled.
- [ ] Role-menu assignment is transactional and adds ancestors.
- [ ] User-role assignment protects `SUPER_ADMIN`.
- [ ] JWT decoder validates issuer and `token_use=access`.
- [ ] Role and permission authorities use separate namespaces.
- [ ] Backend full verification passes.
- [ ] Frontend full verification passes.
- [ ] Authorization documentation is complete.
- [ ] Final Git tree is clean.

## Self-Review Result

- This plan follows the original roadmap: Milestone 3 is RBAC closure, while full system-management CRUD UI remains Milestone 4.
- Existing Milestone 2 tables/read models are reused rather than redesigned.
- Minimal role/menu/user selector APIs are sufficient to exercise authorization assignment; full CRUD APIs remain Milestone 4.
- Frontend dynamic routes use local component mapping and never receive executable Vue code from the backend.
- V3 uses `INSERT IGNORE` for super-admin menu links because V2 already seeded workbench/profile links.
- Known but unauthorized authorization paths redirect to 403; genuinely unknown paths remain 404.
- Integration tests prove backend security; route/button tests prove frontend authorization UX.
- Known Milestone 2 follow-ons for JWT issuer/token-use and authority namespace are intentionally fixed in Task 1.
