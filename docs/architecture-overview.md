# Meridian Framework Architecture Overview

Meridian Framework is a modular monolith foundation for enterprise applications. It combines a Spring Boot 4 backend, a Vue 3 workbench frontend, MySQL/Flyway persistence, JWT authentication, RBAC authorization, explicit row-level data permissions, and a complete local/CI verification workflow.

This document is the architectural map of the repository. It explains the module boundaries, core classes, database model, frontend structure, security/data-permission flows, testing strategy, and current release boundaries. Detailed backend boundary rules and service decomposition are described in [backend-architecture.md](backend-architecture.md).

## 1. Current positioning

Meridian is intentionally not a microservice framework or a general-purpose low-code platform. It is a reproducible enterprise application foundation that can be copied into a real project and extended with business modules.

Current capabilities:

- Spring Boot 4.1.3 / Java 17 modular backend
- MySQL 8, Flyway migrations, MyBatis-Plus, HikariCP
- Vue 3, TypeScript, Vite, Pinia, Vue Router, Tailwind CSS
- JWT access tokens and opaque refresh tokens
- RBAC with roles, menus, route permissions, and endpoint permissions
- User, organization, role, menu, dictionary, configuration, and log management
- Four explicit data-permission scopes
- Docker Compose local environment and production-style image builds
- GitHub Actions CI
- Vitest, Playwright, JUnit, Mockito, Spring Test, and Testcontainers

Intentional boundaries:

- No microservice split
- No multi-tenant isolation
- No workflow engine
- No file service or message center
- No code generator
- No AI workbench
- No plugin marketplace
- No framework SDK or CLI
- No configuration center, registry, or gateway

## 2. Repository layout

```text
meridian-framework/
├── backend/
│   ├── platform/
│   │   ├── meridian-platform-core/
│   │   ├── meridian-platform-web/
│   │   ├── meridian-platform-data/
│   │   ├── meridian-platform-security/
│   │   └── meridian-platform-logging/
│   ├── modules/
│   │   ├── meridian-module-system/
│   │   └── meridian-module-auth/
│   └── meridian-server/
├── frontend/
├── docs/
├── .github/workflows/
├── docker-compose.yml
├── docker-compose.prod.yml
├── Makefile
└── README.md
```

The backend is a modular monolith. `platform` modules contain reusable technical capabilities, `modules` contain business domains, and `meridian-server` assembles the application. The module direction and internal system packages are guarded by ArchUnit tests.

## 3. Backend module architecture

```text
meridian-platform-core
        ↑
meridian-platform-web
meridian-platform-security
meridian-platform-logging

meridian-platform-data

meridian-module-system
    ├── meridian-platform-core
    ├── meridian-platform-data
    └── meridian-platform-security

meridian-module-auth
    ├── meridian-platform-core
    ├── meridian-platform-security
    └── meridian-module-system

meridian-server
    ├── all platform modules
    ├── meridian-module-system
    └── meridian-module-auth
```

### Module responsibilities

| Module | Responsibility |
| --- | --- |
| `meridian-platform-core` | Unified responses, errors, exceptions, and pagination |
| `meridian-platform-web` | OpenAPI, CORS, and global web exception handling |
| `meridian-platform-data` | MyBatis-Plus configuration and pagination |
| `meridian-platform-security` | JWT, Spring Security, authorization snapshot, method security |
| `meridian-platform-logging` | Logging module boundary; currently no production Java classes |
| `meridian-module-system` | System management, RBAC, logs, dictionaries, data permissions |
| `meridian-module-auth` | Login, refresh-token rotation, logout, login logs |
| `meridian-server` | Application bootstrap, profiles, Flyway migrations, health check |

## 4. Platform core

All API responses and business errors flow through this module.

### `ErrorCode`

Stable error-code contract. Every error enum exposes a stable string code.

### `StandardErrorCode`

Platform error codes:

| Value | Code |
| --- | --- |
| `COMMON_SYSTEM_ERROR` | `COMMON_0001` |
| `COMMON_VALIDATION_ERROR` | `COMMON_0002` |
| `COMMON_NOT_FOUND` | `COMMON_0404` |
| `COMMON_METHOD_NOT_ALLOWED` | `COMMON_0405` |
| `COMMON_UNSUPPORTED_MEDIA_TYPE` | `COMMON_0415` |
| `AUTH_UNAUTHORIZED` | `AUTH_1002` |
| `AUTH_FORBIDDEN` | `AUTH_1003` |

Out-of-scope data-permission targets use `COMMON_0404`. Missing current organization uses `COMMON_0002`.

### `BusinessException`

Business exception carrying an `ErrorCode` and HTTP status. The default status is 400.

### `Result<T>`

Unified API response:

```json
{
  "code": 0,
  "message": "success",
  "data": {},
  "traceId": null
}
```

### `PageResult<T>`

Immutable page envelope containing `records`, `total`, `page`, and `size`.

## 5. Platform web

### `OpenApiConfig`

Configures SpringDoc OpenAPI and Swagger UI.

### `WebCorsConfig`

Applies configurable CORS rules.

### `WebCorsProperties`

CORS configuration properties.

### `GlobalExceptionHandler`

Converts the following exceptions into `Result<Void>`:

- `BusinessException`
- `MethodArgumentNotValidException`
- `HttpMessageNotReadableException`
- `HttpRequestMethodNotSupportedException`
- `NoResourceFoundException`
- `HttpMediaTypeNotSupportedException`
- Unexpected `Exception`

### `MeridianErrorController`

Converts Spring MVC `/error` dispatches into the same unified response shape.

## 6. Platform data

### `MybatisPlusConfig`

Registers the MySQL pagination interceptor and caps page size at 200.

There is intentionally no data-permission SQL interceptor. All data-permission SQL is explicit in system mappers.

## 7. Platform security

### `JwtProperties`

JWT issuer, secret, and access/refresh TTLs.

### `RefreshCookieProperties`

Refresh-token cookie name, path, and secure flag.

### `MeridianSecurityConfig`

Spring Security filter chain:

- Stateless sessions
- CSRF disabled
- CORS enabled
- Public login, refresh, logout, health, actuator, and OpenAPI endpoints
- All other endpoints authenticated
- OAuth2 Resource Server JWT decoding
- Official `@EnableMethodSecurity`
- BCrypt password encoder

### `SecurityErrorWriter`

Writes unified 401 and 403 responses.

### `JwtTokenService`

Issues and validates access tokens.

### `MeridianJwtConverter`

Converts a decoded JWT and its `authorities` claim into a `MeridianAuthenticationToken`.

### `SecurityAuthorizationExceptionHandler`

Converts Spring Security `AccessDeniedException` from `@PreAuthorize` into the unified `AUTH_1003` response.

### `PermissionCodeValidator`

Validates permission-code syntax.

### `PermissionProvider`

SPI for loading permissions and role codes by user ID. Implemented by `SystemPermissionService`.

### `OpaqueTokenGenerator`

Creates opaque refresh-token values.

### `TokenHasher`

SHA-256 hashes refresh tokens before persistence.

### `AuthUser`

Authentication user record used by the auth flow and user reload.

### `AuthUserLoader`

SPI for loading authentication users. Implemented by `SystemAuthUserLoader`.

### `CurrentPrincipal`

Principal containing user ID and username.

### `MeridianAuthenticationToken`

Meridian authentication token carrying the current principal and authorities.

## 8. Auth module

### DTOs

- `LoginRequest`
- `LoginResponse`
- `ProfileResponse`
- `RefreshResponse`

### Entities

- `LoginLogEntity` maps `sys_login_log`
- `RefreshTokenEntity` maps `sys_refresh_token`

### `AuthErrorCode`

Authentication-specific error codes:

- `AUTH_1001`
- `AUTH_1004`
- `AUTH_1005`
- `AUTH_1006`

### Authentication service decomposition

The former `AuthService` is split into focused collaborators:

| Service | Responsibility |
| --- | --- |
| `LoginService` | Credential verification, throttling, token issuance, response assembly, and success/failure login logging |
| `RefreshFlowService` | Refresh confirmation, token rotation, authorization snapshot refresh, and response assembly |
| `LogoutService` | Refresh confirmation enforcement, refresh-token revocation, and cookie clearing |
| `AuthorizationSnapshotFactory` | Role, permission, and authority snapshot construction |
| `AuthCookieWriter` | Refresh-cookie reading, writing, and clearing |
| `AuthConfirmationPolicy` | Shared `X-Meridian-Refresh` constants; refresh and logout each enforce the confirmation check |

The controller still exposes the same login, refresh, and logout contracts.

### `RefreshTokenService`

Issues, rotates, revokes, and validates opaque refresh tokens. Only SHA-256 hashes are stored.

### `RefreshCookieService`

Creates and clears the refresh-token cookie.

### `LoginLogWriter`

Writes success and failure login logs with IP and user-agent.

### `AuthClockConfig`

Provides a testable clock.

### `AuthController`

- `POST /api/auth/login`
- `POST /api/auth/refresh`
- `POST /api/auth/logout`

### `CurrentUserController`

- `GET /api/me/menus`
- `GET /api/me/permissions`

## 9. System module

The system module is the largest business module and owns system administration, RBAC, logs, dictionaries, and data permissions. Internally it is feature-first: production code lives under `user`, `role`, `menu`, `organization`, `dictionary`, `configuration`, `loginlog`, `operationlog`, `profile`, `datascope`, or `shared`, rather than root-level technical packages. ArchUnit enforces this package set.

See [backend-architecture.md](backend-architecture.md) for the complete package map and architecture rules.

### Core models

- `DataScope`: enum for `ALL`, `ORG_AND_CHILDREN`, `ORG_ONLY`, and `SELF`
- `DataScopeContext`: user ID, organization ID, organization path, and effective scope
- `MenuNode`: tree node used by frontend navigation and dynamic routes
- `UserSummary`: current-user summary returned after login

### Data-permission services

#### `DataScopeResolver`

1. Loads active role scopes
2. Chooses the broadest scope
3. Defaults to `SELF` when no active role exists
4. Loads the current organization
5. Rejects organization-based scopes when the user has no organization

#### `DataScopeGuard`

Guards user and organization targets:

- `ALL`: allows
- `ORG_AND_CHILDREN`: requires path prefix
- `ORG_ONLY`: requires exact organization
- `SELF`: requires same user or maps to current organization
- Non-`ALL` null organization targets are rejected

Out-of-scope targets return `COMMON_0404`, HTTP 404, and `Data not found`.

### System services

| Service | Responsibility |
| --- | --- |
| `SystemAuthUserLoader` | Loads active users for authentication |
| `SystemPermissionService` | Loads permissions, role codes, and super-admin state |
| `UserAdminQueryService` | User page, detail, and assigned-role reads |
| `UserAdminCommandService` | User create, update, delete, status, and password reset |
| `UserRoleAssignmentService` | Transactional user-role assignment |
| `UserAdminValidator` | User, organization, role, password, data-scope, and protected-role validation |
| `UserAdminAssembler` | User DTO assembly and contact masking |
| `SystemRoleAdminService` | Role CRUD and `dataScope` handling |
| `SystemRoleService` | Role summaries and role-menu assignment |
| `SystemMenuService` | Current-user navigation menus |
| `SystemMenuAdminService` | Menu CRUD |
| `SystemOrganizationService` | Organization tree and CRUD with path maintenance |
| `SystemDictTypeService` | Dictionary types |
| `SystemDictItemService` | Dictionary items |
| `SystemConfigService` | System configuration |
| `SystemLoginLogService` | Login-log queries |
| `SystemOperationLogService` | Operation-log queries |
| `SystemProfileService` | Profile and password management |
| `OperationLogRecorder` | Persists operation logs in a new transaction |

### Operation logging

- `OperationLog` is the method annotation.
- `OperationLogAspect` extracts request context, serializes and masks parameters, truncates payloads, and measures elapsed time.
- `OperationLogRecorder` persists logs with `REQUIRES_NEW`, so log persistence failure does not roll back the business operation.

### Mappers

| Mapper | Responsibility |
| --- | --- |
| `SysUserMapper` | User page/detail/status/role queries and data-scope filtering |
| `SysOrgMapper` | Organization tree and data-scope filtering |
| `SysRoleMapper` | Role and active data-scope queries |
| `SysMenuMapper` | Menu tree and child/assignment checks |
| `SysRoleMenuMapper` | Role-menu links |
| `SysUserRoleMapper` | User-role links |
| `SysConfigMapper` | System configuration |
| `SysDictTypeMapper` | Dictionary types |
| `SysDictItemMapper` | Dictionary items |
| `SysLoginLogMapper` | Login-log page/count with scope filters |
| `SysOperationLogMapper` | Operation-log page/count with scope filters |
| `ProfileRefreshTokenMapper` | Profile refresh-token queries |

All `ORG_AND_CHILDREN` path predicates explicitly escape `|`, `%`, and `_` and use `ESCAPE '|'`.

### Controllers

- `UserAdminController`
- `RoleController`
- `OrganizationController`
- `MenuAdminController`
- `DictTypeController`
- `DictItemController`
- `ConfigController`
- `LoginLogController`
- `OperationLogController`
- `ProfileController`

### Entities

- `SysUserEntity`
- `SysOrgEntity`
- `SysRoleEntity`
- `SysMenuEntity`
- `SysUserRoleEntity`
- `SysRoleMenuEntity`
- `SysConfigEntity`
- `SysDictTypeEntity`
- `SysDictItemEntity`
- `SysLoginLogEntity`
- `SysOperationLogEntity`

### DTO groups

The system module contains request/response records for:

- Configuration
- Dictionary types and items
- Menus
- Organizations
- Users
- Roles
- Profile
- Login and operation logs

## 10. Server module

- `MeridianServerApplication`: Spring Boot entry point
- `HealthController`: `GET /api/health`
- `HealthResponse`: health response record

The server module owns application profiles, Flyway migrations, and final assembly.

## 11. Database model

Flyway migrations:

```text
V1__init_schema.sql
V2__init_auth_data.sql
V3__init_rbac_menus.sql
V4__add_user_reset_password_permission.sql
V5__init_config_log_profile_menus.sql
V6__init_global_dictionary.sql
V7__add_role_data_scope.sql
```

Tables:

```text
sys_org
sys_user
sys_role
sys_menu
sys_user_role
sys_role_menu
sys_config
sys_login_log
sys_operation_log
sys_refresh_token
sys_dict_type
sys_dict_item
```

Core relationships:

```text
sys_user
  ├── sys_user_role -> sys_role
  └── org_id -> sys_org

sys_role
  ├── sys_role_menu -> sys_menu
  └── data_scope

sys_org
  └── parent_id / path

sys_dict_type
  └── sys_dict_item
```

## 12. Request and authorization flow

```text
HTTP request
  ↓
Spring Security JWT authentication
  ↓
JWT authorities become Meridian authentication authorities
  ↓
@PreAuthorize method authorization
  ↓
Service resolves DataScopeContext
  ↓
Read: explicit mapper scope filter
  ↓
Mutation: DataScopeGuard validates target
  ↓
Business operation
  ↓
Unified Result response
```

RBAC decides whether the operation may be called. Data permissions decide which rows can be read or changed.

## 13. Frontend architecture

Technology:

- Vue 3
- TypeScript
- Vite
- Pinia
- Vue Router
- Tailwind CSS
- Axios
- Vitest
- Playwright

### Application structure

```text
frontend/src/
├── app/
├── api/
├── components/
│   ├── business/
│   └── ui/
├── layouts/
├── lib/
├── modules/
├── pages/
├── router/
├── stores/
└── styles/
```

### Core frontend files

- `app/main.ts`: creates the Vue app, installs Pinia and router
- `app/App.vue`: renders `RouterView`
- `router/index.ts`: creates the router and registers the auth guard
- `router/guards.ts`: refreshes sessions, loads permissions, registers dynamic routes, enforces route permissions
- `router/route-components.ts`: maps backend `componentKey` values to Vue components
- `layouts/AppShell.vue`: application shell with navigation and current user
- `layouts/AuthLayout.vue`: login layout
- `lib/http-client.ts`: Axios instance, bearer token, refresh flow, retry, and error types
- `lib/result.ts`: result unwrapping
- `lib/toast.ts`: global toast store
- `lib/modal-behavior.ts`: modal scroll lock, focus capture, and focus trap

### Stores

- `auth-store`: access token and session state
- `user-store`: current user
- `permission-store`: menus, permissions, role codes, and dynamic navigation
- `toast`: toast messages

### API layer

- `api/auth.ts`
- `api/me.ts`
- `api/health.ts`
- `api/system/user.ts`
- `api/system/role.ts`
- `api/system/org.ts`
- `api/system/menu.ts`
- `api/system/dict.ts`
- `api/system/config.ts`
- `api/system/log.ts`

`ROLE_DATA_SCOPES` is the single frontend runtime contract for the four supported scopes.

### Pages

- `/login`
- `/`
- `/profile`
- `/system/users`
- `/system/roles`
- `/system/menus`
- `/system/orgs`
- `/system/dicts`
- `/system/configs`
- `/system/login-logs`
- `/system/operation-logs`
- `/403`
- 404 fallback

### Business components

- `AppMenu`
- `ConfirmDialog`
- `DataTable`
- `DataToolbar`
- `DetailDrawer`
- `DictSelect`
- `FormDrawer`
- `PageHeader`
- `PaginationBar`
- `PermissionControl`
- `StateMessage`
- `StatusBadge`
- `Toast`
- `ToastViewport`

## 14. Testing and verification

Backend coverage:

- Architecture tests for module boundaries, layering, package cycles, and system feature packages
- Unit tests
- Service tests
- H2 mapper tests
- Spring MVC contract tests
- MySQL Testcontainers integration tests
- Flyway migration tests
- RBAC tests
- Data-permission tests

Frontend coverage:

- API tests
- Store tests
- Router tests
- Component tests
- Page tests
- Type-contract tests
- Playwright browser regression

Full verification:

```bash
docker compose config --quiet
cd backend && ./mvnw verify
cd ../frontend && pnpm lint && pnpm test && pnpm typecheck && pnpm build
cd .. && git diff --check
git status --short
```

## 15. CI/CD

CI exists in `.github/workflows/ci.yml` and executes:

- Backend Maven verification
- Frontend lint
- Frontend tests
- Frontend typecheck
- Frontend production build
- Docker Compose validation
- Backend image build
- Frontend image build

The repository does not yet have a complete CD/release pipeline. Release versioning, migration execution, deployment, post-deploy verification, and rollback remain future work.

## 16. Current architecture boundaries

The following remain intentionally unimplemented:

- `CUSTOM_ORG`
- `sys_role_data_org`
- Field-level permissions
- Multi-tenant isolation
- Data-permission caching
- Hidden SQL interceptor
- Complete CD/release automation
- Business-domain modules
- AI workbench

See [known-limitations.md](known-limitations.md) for the formal risk register.
