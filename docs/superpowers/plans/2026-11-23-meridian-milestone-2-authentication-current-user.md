# Meridian Framework Milestone 2: Authentication and Current User Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Implement real authentication and current-user loading: a seeded administrator can log in, rotate refresh tokens, log out, and load profile, menus, and permissions.

**Architecture:** The security platform module owns JWT, Spring Security, current-user abstractions, and permission checks. The system module owns users, roles, menus, and permission queries. The auth module owns login, refresh-token persistence/rotation, logout, cookies, and current-user APIs. The frontend stores the access token in memory, sends it as a Bearer token, refreshes through an HttpOnly cookie, and protects routes through Vue Router guards.

**Tech Stack:** Java 17, Spring Boot 4.1.3, Spring Security 7, Spring Security OAuth2 JWT, MyBatis-Plus 3.5.17, MySQL 8, Flyway, Vue 3, TypeScript, Pinia, Vue Router, Axios, Vitest.

**Spec:** `docs/superpowers/specs/2026-11-22-meridian-framework-design.md`

## Global Constraints

- Maven groupId remains `com.meridian`.
- Java base package remains `com.meridian`.
- Backend API prefix remains `/api`.
- Success response code is numeric `0`; error codes are stable strings.
- Access Token is a Bearer JWT and stays in frontend memory.
- Refresh Token is opaque, stored only as SHA-256 hash, and delivered in an HttpOnly cookie.
- Refresh Token cookie name is `meridian_refresh_token`.
- Refresh and logout requests must send `X-Meridian-Refresh: 1`.
- Access Token lifetime defaults to 7,200 seconds.
- Refresh Token lifetime defaults to 604,800 seconds.
- JWT signature is HS256 with a secret of at least 32 bytes.
- JWT contains user ID, username, issuer, token use, issued/expiry time, and token ID; it does not contain roles or permissions.
- Disabled users cannot log in or continue using an Access Token.
- Roles and permissions are loaded from the database for each authenticated request; no permission data is baked into JWT.
- Production has no default JWT secret and no default database credentials.
- Dev profile initializes the default administrator only when explicitly configured.
- Every task must leave `git diff --check` clean.
- Every task ends with a Git commit.
- Full backend verification is `cd backend && ./mvnw verify`.
- Full frontend verification is `cd frontend && pnpm test && pnpm typecheck && pnpm build`.

## API Contract

### POST /api/auth/login

Request:

```json
{
  "username": "admin",
  "password": "password"
}
```

Success:

```json
{
  "code": 0,
  "message": "success",
  "data": {
    "accessToken": "jwt-value",
    "expiresIn": 7200,
    "user": {
      "id": "1",
      "username": "admin",
      "nickname": "System Administrator",
      "roles": ["SUPER_ADMIN"]
    }
  },
  "traceId": null
}
```

The response also sets:

```text
Set-Cookie: meridian_refresh_token=<opaque-token>; Max-Age=604800; Path=/api/auth; HttpOnly; SameSite=Strict
```

`Secure=true` is added in production.

### POST /api/auth/refresh

Required headers:

```text
X-Meridian-Refresh: 1
Cookie: meridian_refresh_token=<opaque-token>
```

Success:

```json
{
  "code": 0,
  "message": "success",
  "data": {
    "accessToken": "new-jwt",
    "expiresIn": 7200,
    "user": {
      "id": "1",
      "username": "admin",
      "nickname": "System Administrator",
      "roles": ["SUPER_ADMIN"]
    }
  },
  "traceId": null
}
```

The old refresh cookie is replaced. Reusing the old cookie returns `AUTH_1004`.

### POST /api/auth/logout

Required headers:

```text
X-Meridian-Refresh: 1
Cookie: meridian_refresh_token=<opaque-token>
```

Success:

```json
{
  "code": 0,
  "message": "success",
  "data": null,
  "traceId": null
}
```

The refresh cookie is cleared and its database hash is revoked.

### GET /api/me/profile

Success data:

```json
{
  "id": "1",
  "username": "admin",
  "nickname": "System Administrator",
  "roles": ["SUPER_ADMIN"]
}
```

### GET /api/me/menus

Success data:

```json
[
  {
    "id": "1",
    "parentId": null,
    "name": "工作台",
    "type": 2,
    "routePath": "/",
    "componentKey": "dashboard/workbench",
    "icon": null,
    "sort": 1,
    "visible": true,
    "children": []
  }
]
```

### GET /api/me/permissions

Success data:

```json
[
  "profile:view"
]
```

## Error Codes

Add these stable codes:

```text
AUTH_1001  用户名或密码错误
AUTH_1002  登录已过期
AUTH_1003  无权限访问
AUTH_1004  刷新令牌无效或已使用
AUTH_1005  账号已禁用
AUTH_1006  缺少刷新请求标识
```

---

## File Structure

### Backend platform-security

```text
backend/platform/meridian-platform-security/src/main/java/com/meridian/platform/security/
├── config/
│   ├── JwtProperties.java
│   ├── RefreshCookieProperties.java
│   ├── MeridianSecurityConfig.java
│   └── SecurityErrorWriter.java
├── jwt/
│   ├── JwtTokenService.java
│   └── MeridianJwtConverter.java
├── user/
│   ├── AuthUser.java
│   ├── AuthUserLoader.java
│   ├── CurrentPrincipal.java
│   ├── MeridianAuthenticationToken.java
│   └── ActiveUserFilter.java
├── permission/
│   ├── PermissionProvider.java
│   ├── RequirePermission.java
│   └── PermissionAuthorizationAspect.java
└── token/
    ├── OpaqueTokenGenerator.java
    └── TokenHasher.java
```

### Backend module-system

```text
backend/modules/meridian-module-system/src/main/java/com/meridian/modules/system/
├── entity/
│   ├── SysUserEntity.java
│   ├── SysRoleEntity.java
│   ├── SysMenuEntity.java
│   ├── SysUserRoleEntity.java
│   └── SysRoleMenuEntity.java
├── mapper/
│   ├── SysUserMapper.java
│   ├── SysRoleMapper.java
│   ├── SysMenuMapper.java
│   ├── SysUserRoleMapper.java
│   └── SysRoleMenuMapper.java
├── model/
│   ├── MenuNode.java
│   └── UserSummary.java
├── service/
│   ├── SystemAuthUserLoader.java
│   ├── SystemPermissionService.java
│   └── SystemMenuService.java
└── initialization/
    └── InitialAdminInitializer.java
```

### Backend module-auth

```text
backend/modules/meridian-module-auth/src/main/java/com/meridian/modules/auth/
├── controller/
│   ├── AuthController.java
│   └── CurrentUserController.java
├── dto/
│   ├── LoginRequest.java
│   ├── LoginResponse.java
│   ├── TokenUserResponse.java
│   ├── RefreshResponse.java
│   └── ProfileResponse.java
├── entity/
│   ├── RefreshTokenEntity.java
│   └── LoginLogEntity.java
├── mapper/
│   ├── RefreshTokenMapper.java
│   └── LoginLogMapper.java
├── service/
│   ├── AuthService.java
│   ├── RefreshTokenService.java
│   ├── LoginLogService.java
│   └── RefreshCookieService.java
└── support/
    └── RefreshTokenPayload.java
```

### Database

```text
backend/meridian-server/src/main/resources/db/migration/V2__init_auth_data.sql
```

### Frontend

```text
frontend/src/api/
├── auth.ts
├── auth.test.ts
├── me.ts
└── me.test.ts

frontend/src/stores/
├── auth-store.ts
├── auth-store.test.ts
├── user-store.ts
├── permission-store.ts
└── permission-store.test.ts

frontend/src/router/
├── guards.ts
└── guards.test.ts

frontend/src/modules/auth/
└── LoginPage.vue
```

---

### Task 1: Module Dependencies and Security Configuration Baseline

**Files:**
- Modify: `backend/platform/meridian-platform-security/pom.xml`
- Modify: `backend/modules/meridian-module-system/pom.xml`
- Modify: `backend/modules/meridian-module-auth/pom.xml`
- Modify: `backend/meridian-server/src/main/resources/application.yml`
- Modify: `backend/meridian-server/src/main/resources/application-dev.yml`
- Modify: `backend/meridian-server/src/main/resources/application-prod.yml`
- Modify: `.env.example`
- Modify: `README.md`

**Interfaces:**
- Produces configuration prefix `meridian.security.jwt`.
- Produces dev-only initial-admin configuration prefix `meridian.security.initial-admin`.
- Consumes existing CORS properties.

- [ ] **Step 1: Update Maven dependencies**

In `backend/platform/meridian-platform-security/pom.xml`, add compile dependencies:

```xml
<dependency>
  <groupId>org.springframework.boot</groupId>
  <artifactId>spring-boot-starter-web</artifactId>
</dependency>
<dependency>
  <groupId>org.springframework.boot</groupId>
  <artifactId>spring-boot-starter-security</artifactId>
</dependency>
<dependency>
  <groupId>org.springframework.boot</groupId>
  <artifactId>spring-boot-starter-oauth2-resource-server</artifactId>
</dependency>
<dependency>
  <groupId>org.springframework.boot</groupId>
  <artifactId>spring-boot-starter-aop</artifactId>
</dependency>
```

In `backend/modules/meridian-module-system/pom.xml`, add:

```xml
<dependency>
  <groupId>com.meridian</groupId>
  <artifactId>meridian-platform-security</artifactId>
  <version>${project.version}</version>
</dependency>
<dependency>
  <groupId>org.springframework.boot</groupId>
  <artifactId>spring-boot-starter</artifactId>
</dependency>
<dependency>
  <groupId>org.springframework.boot</groupId>
  <artifactId>spring-boot-starter-test</artifactId>
  <scope>test</scope>
</dependency>
```

In `backend/modules/meridian-module-auth/pom.xml`, add:

```xml
<dependency>
  <groupId>com.meridian</groupId>
  <artifactId>meridian-module-system</artifactId>
  <version>${project.version}</version>
</dependency>
<dependency>
  <groupId>org.springframework.boot</groupId>
  <artifactId>spring-boot-starter-web</artifactId>
</dependency>
<dependency>
  <groupId>org.springframework.boot</groupId>
  <artifactId>spring-boot-starter-security</artifactId>
</dependency>
```

- [ ] **Step 2: Add configuration values**

Base `application.yml`:

```yaml
meridian:
  security:
    jwt:
      issuer: meridian-framework
      access-token-ttl-seconds: ${MERIDIAN_ACCESS_TOKEN_TTL_SECONDS:7200}
      refresh-token-ttl-seconds: ${MERIDIAN_REFRESH_TOKEN_TTL_SECONDS:604800}
    refresh-cookie:
      name: meridian_refresh_token
      path: /api/auth
      secure: ${MERIDIAN_REFRESH_COOKIE_SECURE:false}
```

Dev `application-dev.yml`:

```yaml
meridian:
  security:
    jwt:
      secret: ${APP_SECURITY_JWT_SECRET:local-development-only-secret-that-is-at-least-32-bytes}
    refresh-cookie:
      secure: false
    initial-admin:
      enabled: true
      username: ${MERIDIAN_INITIAL_ADMIN_USERNAME:admin}
      password: ${MERIDIAN_INITIAL_ADMIN_PASSWORD:}
```

Prod `application-prod.yml`:

```yaml
meridian:
  security:
    jwt:
      secret: ${APP_SECURITY_JWT_SECRET}
    refresh-cookie:
      secure: ${MERIDIAN_REFRESH_COOKIE_SECURE:true}
    initial-admin:
      enabled: false
```

Add to `.env.example`:

```dotenv
APP_SECURITY_JWT_SECRET=change-this-secret-before-any-real-deployment-change-this
MERIDIAN_ACCESS_TOKEN_TTL_SECONDS=7200
MERIDIAN_REFRESH_TOKEN_TTL_SECONDS=604800
MERIDIAN_INITIAL_ADMIN_USERNAME=admin
MERIDIAN_INITIAL_ADMIN_PASSWORD=change-this-initial-admin-password
```

- [ ] **Step 3: Document required local values**

In `README.md`, under local startup, state:

```markdown
Before the first dev startup, set a local initial administrator password in `.env`:

```dotenv
MERIDIAN_INITIAL_ADMIN_USERNAME=admin
MERIDIAN_INITIAL_ADMIN_PASSWORD=<local-strong-password>
```

The initializer runs only when `sys_user` is empty and the `dev` profile is active.
```

- [ ] **Step 4: Verify compilation**

Run:

```bash
cd backend && ./mvnw -DskipTests install
git diff --check
```

Expected: all nine modules build successfully.

- [ ] **Step 5: Commit**

```bash
git add backend .env.example README.md
git commit -m "build: add Meridian authentication module dependencies"
```

---

### Task 2: JWT, Token Hashing, and Security Primitives

**Files:**
- Create all platform-security files listed in File Structure except `MeridianSecurityConfig.java`
- Test: `JwtTokenServiceTest.java`
- Test: `TokenHasherTest.java`
- Test: `OpaqueTokenGeneratorTest.java`
- Test: `PermissionAuthorizationAspectTest.java`

**Interfaces:**
- Produces `JwtTokenService.issueAccessToken(Long userId, String username): IssuedToken`
- Produces `JwtTokenService.parseAccessJwt(String token): Jwt`
- Produces `TokenHasher.sha256Hex(String value): String`
- Produces `OpaqueTokenGenerator.createRefreshToken(): String`
- Produces `AuthUserLoader`, `PermissionProvider`, and `RequirePermission`.

- [ ] **Step 1: Write failing token tests**

Create `JwtTokenServiceTest`:

```java
package com.meridian.platform.security.jwt;

import com.meridian.platform.security.config.JwtProperties;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;

import static org.assertj.core.api.Assertions.assertThat;

class JwtTokenServiceTest {

    @Test
    void issueAndParseAccessToken() {
        JwtProperties properties = new JwtProperties(
                "test-secret-test-secret-test-secret-123456",
                "meridian-framework",
                Duration.ofSeconds(120),
                Duration.ofDays(7)
        );
        JwtTokenService service = new JwtTokenService(properties);

        JwtTokenService.IssuedToken issued = service.issueAccessToken(1L, "admin");
        Jwt parsed = service.parseAccessJwt(issued.value());

        assertThat(parsed.getSubject()).isEqualTo("1");
        assertThat(parsed.getClaimAsString("username")).isEqualTo("admin");
        assertThat(parsed.getClaimAsString("token_use")).isEqualTo("access");
        assertThat(parsed.getIssuer().toString()).isEqualTo("meridian-framework");
    }
}
```

Create `TokenHasherTest`:

```java
package com.meridian.platform.security.token;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TokenHasherTest {

    @Test
    void hashesAreStableAndDoNotExposeValue() {
        TokenHasher hasher = new TokenHasher();

        assertThat(hasher.sha256Hex("abc")).isEqualTo(hasher.sha256Hex("abc"));
        assertThat(hasher.sha256Hex("abc")).hasSize(64);
        assertThat(hasher.sha256Hex("abc")).doesNotContain("abc");
    }
}
```

Create `OpaqueTokenGeneratorTest`:

```java
package com.meridian.platform.security.token;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class OpaqueTokenGeneratorTest {

    @Test
    void createsUrlSafeOpaqueTokens() {
        OpaqueTokenGenerator generator = new OpaqueTokenGenerator();
        String token = generator.createRefreshToken();

        assertThat(token).hasSizeGreaterThan(40);
        assertThat(token).matches("[A-Za-z0-9_-]+");
        assertThat(token).isNotEqualTo(generator.createRefreshToken());
    }
}
```

Run:

```bash
cd backend && ./mvnw -pl platform/meridian-platform-security test
```

Expected: compilation fails because security primitives do not exist.

- [ ] **Step 2: Implement properties and token services**

`JwtProperties.java`:

```java
package com.meridian.platform.security.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "meridian.security.jwt")
public record JwtProperties(
        String secret,
        String issuer,
        Duration accessTokenTtlSeconds,
        Duration refreshTokenTtlSeconds
) {
    public JwtProperties {
        if (secret == null || secret.getBytes().length < 32) {
            throw new IllegalStateException("JWT secret must contain at least 32 bytes");
        }
        if (issuer == null || issuer.isBlank()) {
            throw new IllegalStateException("JWT issuer is required");
        }
        if (accessTokenTtlSeconds == null || accessTokenTtlSeconds.isNegative() || accessTokenTtlSeconds.isZero()) {
            throw new IllegalStateException("Access token TTL must be positive");
        }
        if (refreshTokenTtlSeconds == null || refreshTokenTtlSeconds.isNegative() || refreshTokenTtlSeconds.isZero()) {
            throw new IllegalStateException("Refresh token TTL must be positive");
        }
    }
}
```

`RefreshCookieProperties.java`:

```java
package com.meridian.platform.security.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "meridian.security.refresh-cookie")
public record RefreshCookieProperties(
        String name,
        String path,
        boolean secure
) {
    public RefreshCookieProperties {
        if (name == null || name.isBlank()) {
            throw new IllegalStateException("Refresh cookie name is required");
        }
        if (path == null || path.isBlank()) {
            throw new IllegalStateException("Refresh cookie path is required");
        }
    }
}
```

`JwtTokenService.java`:

```java
package com.meridian.platform.security.jwt;

import com.meridian.platform.security.config.JwtProperties;
import java.time.Instant;
import java.util.UUID;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.stereotype.Service;

@Service
public class JwtTokenService {
    private final JwtProperties properties;
    private final NimbusJwtEncoder encoder;
    private final JwtDecoder decoder;

    public JwtTokenService(JwtProperties properties) {
        this.properties = properties;
        SecretKeySpec key = new SecretKeySpec(
                properties.secret().getBytes(),
                "HmacSHA256"
        );
        this.encoder = NimbusJwtEncoder.withSecretKey(key).build();
        this.decoder = NimbusJwtDecoder.withSecretKey(key)
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
    }

    public IssuedToken issueAccessToken(Long userId, String username) {
        Instant issuedAt = Instant.now();
        Instant expiresAt = issuedAt.plus(properties.accessTokenTtlSeconds());
        JwtClaimsSet claims = new JwtClaimsSet.Builder()
                .issuer(properties.issuer())
                .subject(String.valueOf(userId))
                .id(UUID.randomUUID().toString())
                .issuedAt(issuedAt)
                .expiresAt(expiresAt)
                .claim("username", username)
                .claim("token_use", "access")
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        String token = encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        return new IssuedToken(token, expiresAt);
    }

    public Jwt parseAccessJwt(String token) {
        Jwt jwt = decoder.decode(token);
        if (!"access".equals(jwt.getClaimAsString("token_use"))) {
            throw new IllegalArgumentException("Not an access token");
        }
        return jwt;
    }

    public long accessTtlSeconds() {
        return properties.accessTokenTtlSeconds().toSeconds();
    }

    public record IssuedToken(String value, Instant expiresAt) {}
}
```

`TokenHasher.java`:

```java
package com.meridian.platform.security.token;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import org.springframework.stereotype.Service;

@Service
public class TokenHasher {
    public String sha256Hex(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is unavailable", ex);
        }
    }
}
```

`OpaqueTokenGenerator.java`:

```java
package com.meridian.platform.security.token;

import java.security.SecureRandom;
import java.util.Base64;
import org.springframework.stereotype.Service;

@Service
public class OpaqueTokenGenerator {
    private final SecureRandom random = new SecureRandom();

    public String createRefreshToken() {
        byte[] bytes = new byte[48];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
```

- [ ] **Step 3: Implement current-user and permission abstractions**

`AuthUser.java`:

```java
package com.meridian.platform.security.user;

public record AuthUser(
        Long id,
        String username,
        String passwordHash,
        String nickname,
        boolean enabled
) {}
```

`AuthUserLoader.java`:

```java
package com.meridian.platform.security.user;

import java.util.Optional;

public interface AuthUserLoader {
    Optional<AuthUser> findByUsername(String username);
    Optional<AuthUser> findActiveById(Long userId);
}
```

`CurrentPrincipal.java`:

```java
package com.meridian.platform.security.user;

import java.security.Principal;

public record CurrentPrincipal(Long userId, String username) implements Principal {
    @Override
    public String getName() {
        return username;
    }
}
```

`PermissionProvider.java`:

```java
package com.meridian.platform.security.permission;

import java.util.Set;

public interface PermissionProvider {
    Set<String> loadPermissions(Long userId);
    Set<String> loadRoleCodes(Long userId);
    boolean isSuperAdmin(Long userId);
}
```

`RequirePermission.java`:

```java
package com.meridian.platform.security.permission;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface RequirePermission {
    String value();
}
```

- [ ] **Step 4: Verify security primitive tests**

Run:

```bash
cd backend && ./mvnw -pl platform/meridian-platform-security test
```

Expected: all tests pass.

- [ ] **Step 5: Commit**

```bash
git add backend/platform/meridian-platform-security
git commit -m "feat: add Meridian JWT and security primitives"
```

---

### Task 3: System User, Role, Menu Read Model

**Files:**
- Create entities, mappers, models, and services under `meridian-module-system`
- Test: `SystemAuthUserLoaderTest.java`
- Test: `SystemPermissionServiceTest.java`
- Test: `SystemMenuServiceTest.java`

**Interfaces:**
- Produces `SystemAuthUserLoader implements AuthUserLoader`
- Produces `SystemPermissionService implements PermissionProvider`
- Produces `SystemMenuService.loadMenuTree(Long userId): List<MenuNode>`
- Produces `SystemMenuService.loadFlatMenus(Long userId): List<MenuNode>`

- [ ] **Step 1: Write failing service tests**

Use MyBatis-Plus mocked mapper calls where SQL behavior is covered later by the server integration test.

`SystemAuthUserLoaderTest` must verify:

```java
package com.meridian.modules.system.service;

import com.meridian.modules.system.entity.SysUserEntity;
import com.meridian.modules.system.mapper.SysUserMapper;
import com.meridian.platform.security.user.AuthUser;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class SystemAuthUserLoaderTest {

    @Test
    void activeUserMapsToSecurityAuthUser() {
        SysUserMapper mapper = Mockito.mock(SysUserMapper.class);
        Mockito.when(mapper.selectActiveOrDisabledByUsername("admin"))
                .thenReturn(user(1));

        SystemAuthUserLoader loader = new SystemAuthUserLoader(mapper);

        Optional<AuthUser> result = loader.findByUsername("admin");

        assertThat(result).isPresent();
        assertThat(result.orElseThrow().id()).isEqualTo(1L);
        assertThat(result.orElseThrow().username()).isEqualTo("admin");
        assertThat(result.orElseThrow().enabled()).isTrue();
    }

    @Test
    void findActiveByIdRejectsDisabledUser() {
        SysUserMapper mapper = Mockito.mock(SysUserMapper.class);
        SysUserEntity disabled = user(1);
        disabled.setStatus(0);
        Mockito.when(mapper.selectAnyStatusById(1L)).thenReturn(disabled);

        assertThat(new SystemAuthUserLoader(mapper).findActiveById(1L)).isEmpty();
    }

    private SysUserEntity user(long id) {
        SysUserEntity entity = new SysUserEntity();
        entity.setId(id);
        entity.setUsername("admin");
        entity.setPasswordHash("hash");
        entity.setNickname("Administrator");
        entity.setStatus(1);
        return entity;
    }
}
```

Create `SystemPermissionServiceTest` with three tests:

```java
@Test
void superAdminLoadsEveryEnabledPermission() {
    Mockito.when(menuMapper.selectAllPermissions()).thenReturn(List.of("profile:view"));
    Mockito.when(roleMapper.selectRoleCodes(1L)).thenReturn(List.of("SUPER_ADMIN"));

    assertThat(service.loadPermissions(1L)).containsExactly("profile:view");
    assertThat(service.isSuperAdmin(1L)).isTrue();
}
```

```java
@Test
void normalUserLoadsOnlyAuthorizedPermissions() {
    Mockito.when(roleMapper.selectRoleCodes(2L)).thenReturn(List.of("USER"));
    Mockito.when(menuMapper.selectUserPermissions(2L)).thenReturn(List.of("profile:view"));

    assertThat(service.loadPermissions(2L)).containsExactly("profile:view");
    assertThat(service.isSuperAdmin(2L)).isFalse();
}
```

```java
@Test
void roleCodesComeFromRoleQuery() {
    Mockito.when(roleMapper.selectRoleCodes(2L)).thenReturn(List.of("USER"));

    assertThat(service.loadRoleCodes(2L)).containsExactly("USER");
}
```

Create `SystemMenuServiceTest` with:

```java
@Test
void flatMenusBecomeSortedTree() {
    MenuNode parent = new MenuNode("1", null, "父级", 1, "/system", "system/index", null, 2, true, List.of());
    MenuNode child = new MenuNode("2", "1", "用户", 2, "/system/users", "system/users/index", null, 2, true, List.of());
    MenuNode first = new MenuNode("3", "1", "组织", 2, "/system/orgs", "system/orgs/index", null, 1, true, List.of());
    Mockito.when(menuMapper.selectUserMenus(1L)).thenReturn(List.of(parent, child, first));

    List<MenuNode> tree = service.loadMenuTree(1L);

    assertThat(tree).hasSize(1);
    assertThat(tree.get(0).id()).isEqualTo("1");
    assertThat(tree.get(0).children()).extracting(MenuNode::id).containsExactly("3", "2");
}
```

Disabled and invisible filtering is asserted at the SQL integration layer in Task 6; unit tests must not pretend mapper mocks prove SQL filtering.

- [ ] **Step 2: Implement entities**

Use MyBatis-Plus annotations. Exact table and field mappings:

```java
@TableName("sys_user")
public class SysUserEntity {
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;
    private String username;
    private String passwordHash;
    private String nickname;
    private String email;
    private String phone;
    private Long orgId;
    private String avatarUrl;
    private LocalDateTime lastLoginAt;
    private Long createdBy;
    private LocalDateTime createdAt;
    private Long updatedBy;
    private LocalDateTime updatedAt;
    private Integer status;
    private String remark;
    @TableLogic
    private Integer deleted;
}
```

Create the other entities with these exact fields and Lombok-free getters/setters:

```text
SysRoleEntity:
  id, name, code, description, createdBy, createdAt, updatedBy,
  updatedAt, status, remark, deleted

SysMenuEntity:
  id, parentId, name, type, routePath, componentKey, permission,
  icon, sort, visible, createdBy, createdAt, updatedBy, updatedAt,
  status, remark, deleted

SysUserRoleEntity:
  id, userId, roleId, createdAt

SysRoleMenuEntity:
  id, roleId, menuId, createdAt
```

All `id` fields use `@TableId(type = IdType.ASSIGN_ID)`.
All `deleted` fields use `@TableLogic`.
Class-level `@TableName` values are `sys_role`, `sys_menu`, `sys_user_role`, and `sys_role_menu` respectively.
Do not add Lombok.

- [ ] **Step 3: Implement mappers and queries**

All mappers extend `BaseMapper<Entity>`.

Add these methods to `SysUserMapper`:

```java
@Select("""
        SELECT * FROM sys_user
        WHERE username = #{username} AND deleted = 0
        LIMIT 1
        """)
SysUserEntity selectActiveOrDisabledByUsername(String username);

@Select("""
        SELECT * FROM sys_user
        WHERE id = #{userId} AND deleted = 0
        LIMIT 1
        """)
SysUserEntity selectAnyStatusById(Long userId);

@Select("SELECT COUNT(*) FROM sys_user WHERE deleted = 0")
long countActiveRecords();
```

Add to `SysMenuMapper`:

```java
@Select("""
        SELECT DISTINCT m.* FROM sys_menu m
        JOIN sys_role_menu rm ON rm.menu_id = m.id
        JOIN sys_role r ON r.id = rm.role_id
        JOIN sys_user_role ur ON ur.role_id = r.id
        WHERE ur.user_id = #{userId}
          AND m.deleted = 0 AND m.status = 1
          AND r.deleted = 0 AND r.status = 1
        ORDER BY m.sort, m.id
        """)
List<SysMenuEntity> selectUserMenus(Long userId);

@Select("""
        SELECT DISTINCT m.permission FROM sys_menu m
        JOIN sys_role_menu rm ON rm.menu_id = m.id
        JOIN sys_role r ON r.id = rm.role_id
        JOIN sys_user_role ur ON ur.role_id = r.id
        WHERE ur.user_id = #{userId}
          AND m.deleted = 0 AND m.status = 1 AND m.permission IS NOT NULL
          AND r.deleted = 0 AND r.status = 1
        ORDER BY m.permission
        """)
List<String> selectUserPermissions(Long userId);

@Select("""
        SELECT permission FROM sys_menu
        WHERE deleted = 0 AND status = 1 AND permission IS NOT NULL
        ORDER BY permission
        """)
List<String> selectAllPermissions();
```

Add role queries to `SysRoleMapper`:

```java
@Select("""
        SELECT DISTINCT r.code FROM sys_role r
        JOIN sys_user_role ur ON ur.role_id = r.id
        WHERE ur.user_id = #{userId}
          AND r.deleted = 0 AND r.status = 1
        ORDER BY r.code
        """)
List<String> selectRoleCodes(Long userId);
```

- [ ] **Step 4: Implement models and services**

`MenuNode.java`:

```java
package com.meridian.modules.system.model;

import java.util.ArrayList;
import java.util.List;

public record MenuNode(
        String id,
        String parentId,
        String name,
        Integer type,
        String routePath,
        String componentKey,
        String icon,
        Integer sort,
        Boolean visible,
        List<MenuNode> children
) {
    public MenuNode {
        children = children == null ? new ArrayList<>() : new ArrayList<>(children);
    }
}
```

`UserSummary.java`:

```java
package com.meridian.modules.system.model;

import java.util.Set;

public record UserSummary(
        Long id,
        String username,
        String nickname,
        Set<String> roles
) {}
```

Implement services with constructor injection. `SystemMenuService` maps IDs to strings for JSON and recursively builds children. It must return an immutable input list view to callers after tree construction.

- [ ] **Step 5: Verify module tests**

Run:

```bash
cd backend && ./mvnw -pl modules/meridian-module-system test
```

Expected: all tests pass.

- [ ] **Step 6: Commit**

```bash
git add backend/modules/meridian-module-system
git commit -m "feat: add Meridian system user permission read model"
```

---

### Task 4: Auth Seed Data and Initial Administrator

**Files:**
- Create: `backend/meridian-server/src/main/resources/db/migration/V2__init_auth_data.sql`
- Create: `backend/modules/meridian-module-system/src/main/java/com/meridian/modules/system/initialization/InitialAdminInitializer.java`
- Test: `InitialAdminInitializerTest.java`

**Interfaces:**
- Produces fixed seed IDs used by tests:
  - root organization `1`
  - `SUPER_ADMIN` role `1`
  - `USER` role `2`
  - workbench menu `1`
  - profile menu `2`
  - profile view button `3`
- Produces an initializer that creates the admin user only when `sys_user` is empty.

- [ ] **Step 1: Create V2 migration**

```sql
INSERT INTO sys_org(id, parent_id, name, path, sort, status, remark)
VALUES (1, NULL, 'Meridian', '/1/', 1, 1, 'Default root organization');

INSERT INTO sys_role(id, name, code, description, status)
VALUES
  (1, '超级管理员', 'SUPER_ADMIN', 'Built-in super administrator', 1),
  (2, '普通用户', 'USER', 'Basic signed-in user', 1);

INSERT INTO sys_menu(id, parent_id, name, type, route_path, component_key, permission, icon, sort, visible, status)
VALUES
  (1, NULL, '工作台', 2, '/', 'dashboard/workbench', NULL, NULL, 1, 1, 1),
  (2, NULL, '个人中心', 2, '/profile', 'profile/index', NULL, NULL, 2, 1, 1),
  (3, 2, '查看个人中心', 3, NULL, NULL, 'profile:view', NULL, 1, 1, 1);

INSERT INTO sys_role_menu(id, role_id, menu_id)
VALUES
  (1, 1, 1), (2, 1, 2), (3, 1, 3),
  (4, 2, 1), (5, 2, 2), (6, 2, 3);

INSERT INTO sys_config(id, config_key, config_name, config_value, value_type, description)
VALUES
  (1, 'site.name', '站点名称', 'Meridian Framework', 'string', 'Default site name'),
  (2, 'system.default-home', '默认首页', '/', 'string', 'Default workbench route');
```

- [ ] **Step 2: Write failing initializer test**

Test cases:

```text
1. disabled initializer performs no inserts
2. enabled initializer does nothing when user count > 0
3. enabled initializer inserts one enabled SUPER_ADMIN user with BCrypt hash and role link
4. enabled initializer fails when password is blank
5. enabled initializer fails when password is shorter than 8 characters
6. enabled initializer fails when password equals username
```

- [ ] **Step 3: Implement initializer**

```java
package com.meridian.modules.system.initialization;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.meridian.modules.system.entity.SysUserEntity;
import com.meridian.modules.system.entity.SysUserRoleEntity;
import com.meridian.modules.system.mapper.SysUserMapper;
import com.meridian.modules.system.mapper.SysUserRoleMapper;
import java.time.LocalDateTime;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

@Configuration
@ConditionalOnProperty(prefix = "meridian.security.initial-admin", name = "enabled", havingValue = "true")
public class InitialAdminInitializer {

    @Bean
    ApplicationRunner initialAdminRunner(
            SysUserMapper userMapper,
            SysUserRoleMapper userRoleMapper,
            PasswordEncoder passwordEncoder,
            @Value("${meridian.security.initial-admin.username}") String username,
            @Value("${meridian.security.initial-admin.password}") String password
    ) {
        return args -> initialize(userMapper, userRoleMapper, passwordEncoder, username, password);
    }

    @Transactional
    void initialize(
            SysUserMapper userMapper,
            SysUserRoleMapper userRoleMapper,
            PasswordEncoder encoder,
            String username,
            String password
    ) {
        validate(username, password);
        if (userMapper.countActiveRecords() > 0) {
            return;
        }

        SysUserEntity user = new SysUserEntity();
        user.setUsername(username);
        user.setPasswordHash(encoder.encode(password));
        user.setNickname("System Administrator");
        user.setOrgId(1L);
        user.setStatus(1);
        user.setCreatedAt(LocalDateTime.now());
        user.setUpdatedAt(LocalDateTime.now());
        userMapper.insert(user);

        SysUserRoleEntity link = new SysUserRoleEntity();
        link.setUserId(user.getId());
        link.setRoleId(1L);
        link.setCreatedAt(LocalDateTime.now());
        userRoleMapper.insert(link);
    }

    private void validate(String username, String password) {
        if (password == null || password.isBlank() || password.length() < 8) {
            throw new IllegalStateException("Initial admin password must be at least 8 characters");
        }
        if (password.equals(username)) {
            throw new IllegalStateException("Initial admin password must differ from username");
        }
    }
}
```

Ensure transaction support comes from Spring Boot auto-configuration.

- [ ] **Step 4: Verify migration and initializer tests**

Run:

```bash
cd backend && ./mvnw -pl modules/meridian-module-system test
git diff --check
```

- [ ] **Step 5: Commit**

```bash
git add backend
git commit -m "feat: seed Meridian authentication data"
```

---

### Task 5: Refresh Token Persistence, Cookies, and Auth Endpoints

**Files:**
- Create auth module DTOs, entities, mappers, and services
- Create `AuthController.java`
- Test: `RefreshTokenServiceTest.java`
- Test: `RefreshCookieServiceTest.java`
- Test: `AuthServiceTest.java`

**Interfaces:**
- Produces `POST /api/auth/login`
- Produces `POST /api/auth/refresh`
- Produces `POST /api/auth/logout`
- Produces refresh-token rotation and revocation.

- [ ] **Step 1: Write failing auth service tests**

Required cases:

```text
1. login succeeds and records a success log
2. unknown user and wrong password both throw AUTH_1001
3. disabled user throws AUTH_1005
4. successful refresh rotates token and links old id to new id
5. expired, missing, and revoked refresh tokens throw AUTH_1004
6. refresh rejects disabled users
7. logout revokes current refresh token
8. refresh/logout without X-Meridian-Refresh throws AUTH_1006
```

- [ ] **Step 2: Implement entities and mappers**

`RefreshTokenEntity` maps every `sys_refresh_token` column. Add:

```java
@Select("SELECT * FROM sys_refresh_token WHERE token_hash = #{tokenHash} LIMIT 1")
RefreshTokenEntity findByHash(String tokenHash);

@Update("""
        UPDATE sys_refresh_token
        SET revoked_at = #{revokedAt}, replaced_by = #{replacedBy}
        WHERE id = #{id} AND revoked_at IS NULL
        """)
int rotate(@Param("id") Long id, @Param("revokedAt") LocalDateTime revokedAt, @Param("replacedBy") Long replacedBy);

@Update("UPDATE sys_refresh_token SET revoked_at = #{revokedAt} WHERE id = #{id} AND revoked_at IS NULL")
int revoke(@Param("id") Long id, @Param("revokedAt") LocalDateTime revokedAt);
```

`LoginLogEntity` maps every `sys_login_log` column. Insert through `BaseMapper`.

- [ ] **Step 3: Implement cookie service**

`RefreshCookieService` must:

```java
public ResponseCookie create(String token, Duration maxAge)
public ResponseCookie clear()
```

Use:

```java
ResponseCookie.from(properties.name(), token)
        .httpOnly(true)
        .secure(properties.secure())
        .sameSite("Strict")
        .path(properties.path())
        .maxAge(maxAge)
        .build()
```

`clear()` uses `maxAge(0)`, the same name/path/HttpOnly/SameSite settings, and the configured secure flag. The service constructor takes `RefreshCookieProperties`.

- [ ] **Step 4: Implement refresh service**

Pseudo-authoritative flow:

```text
hash incoming token
select by hash
if absent/expired/revoked -> AUTH_1004
load active user
if absent/disabled -> AUTH_1005
generate new opaque token
insert new row with user id, hash, expiry, IP, user agent
rotate old row: revoked_at now, replaced_by new id
return new opaque token and database id
```

The method must be transactional.

- [ ] **Step 5: Implement login, refresh, logout controller**

Controller signatures:

```java
@PostMapping("/auth/login")
public Result<LoginResponse> login(
        @Valid @RequestBody LoginRequest request,
        HttpServletRequest httpRequest,
        HttpServletResponse httpResponse
)

@PostMapping("/auth/refresh")
public Result<RefreshResponse> refresh(
        HttpServletRequest httpRequest,
        HttpServletResponse httpResponse
)

@PostMapping("/auth/logout")
public Result<Void> logout(
        HttpServletRequest httpRequest,
        HttpServletResponse httpResponse
)
```

Login:

```text
validate body
load user by username
BCrypt match
check enabled status
issue access token
issue refresh token and cookie
write login success log
return access token, expiry seconds, and user summary
```

Refresh:

```text
require X-Meridian-Refresh=1
read cookie
rotate token
issue new access token
set new cookie
return access token, expiry seconds, and user summary
```

Logout:

```text
require X-Meridian-Refresh=1
read cookie if present
revoke matching hash
clear cookie
return success no data
```

Never log password, Authorization header, Cookie, or refresh token.

- [ ] **Step 6: Verify auth module tests**

Run:

```bash
cd backend && ./mvnw -pl modules/meridian-module-auth test
```

- [ ] **Step 7: Commit**

```bash
git add backend/modules/meridian-module-auth
git commit -m "feat: add Meridian login refresh and logout"
```

---

### Task 6: Spring Security Wiring and Current User APIs

**Files:**
- Create: `MeridianSecurityConfig.java`
- Create: `SecurityErrorWriter.java`
- Create: `MeridianJwtConverter.java`
- Create: `ActiveUserFilter.java`
- Create: `PermissionAuthorizationAspect.java`
- Create: `CurrentUserController.java`
- Test: `MeridianSecurityConfigTest.java`
- Test: `PermissionAuthorizationAspectTest.java`

**Interfaces:**
- Produces stateless JWT SecurityFilterChain.
- Produces unified 401/403 JSON responses.
- Produces `GET /api/me/profile`, `/api/me/menus`, `/api/me/permissions`.

- [ ] **Step 1: Implement JWT converter and active-user filter**

`MeridianJwtConverter` converts a decoded JWT into a `MeridianAuthenticationToken` with `CurrentPrincipal`, one `ROLE_USER` authority, and JWT details.

`ActiveUserFilter`:

```text
if no MeridianAuthenticationToken -> continue
load active AuthUser by principal.userId
if absent -> clear SecurityContext and write AUTH_1002
load permissions and role codes
replace authentication token with authorities:
  ROLE_<safe_role_code_without_invalid_chars>
  permission code for each permission
continue
```

Role authority conversion:

```text
SUPER_ADMIN -> ROLE_SUPER_ADMIN
```

- [ ] **Step 2: Implement security filter chain**

```java
@Bean
SecurityFilterChain meridianSecurityFilterChain(HttpSecurity http, JwtDecoder decoder) throws Exception {
    http.csrf(AbstractHttpConfigurer::disable)
        .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .authorizeHttpRequests(auth -> auth
            .requestMatchers(HttpMethod.POST, "/api/auth/login", "/api/auth/refresh", "/api/auth/logout").permitAll()
            .requestMatchers("/api/health", "/actuator/health", "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
            .anyRequest().authenticated())
        .exceptionHandling(handling -> handling
            .authenticationEntryPoint(this::writeUnauthorized)
            .accessDeniedHandler(this::writeForbidden))
        .oauth2ResourceServer(oauth -> oauth.jwt(jwt -> jwt.jwtAuthenticationConverter(jwtConverter())))
        .addFilterAfter(activeUserFilter, BearerTokenAuthenticationFilter.class);
    return http.build();
}
```

Expose:

```java
@Bean
PasswordEncoder meridianPasswordEncoder() {
    return new BCryptPasswordEncoder();
}

@Bean
JwtDecoder meridianJwtDecoder(JwtProperties properties) {
    SecretKeySpec key = new SecretKeySpec(properties.secret().getBytes(), "HmacSHA256");
    return NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
}
```

- [ ] **Step 3: Implement permission aspect**

`PermissionAuthorizationAspect` intercepts `@RequirePermission`. It must:

```text
read current MeridianAuthenticationToken
if absent -> AUTH_1002
if authority equals required permission or ROLE_SUPER_ADMIN -> proceed
otherwise -> AUTH_1003
```

Do not call the database again in the aspect; `ActiveUserFilter` already refreshed authorities.

- [ ] **Step 4: Implement current user controller**

```java
@RestController
@RequestMapping("/api/me")
public class CurrentUserController {

    @GetMapping("/profile")
    public Result<ProfileResponse> profile() { ... }

    @GetMapping("/menus")
    public Result<List<MenuNode>> menus() { ... }

    @GetMapping("/permissions")
    public Result<List<String>> permissions() { ... }
}
```

Resolve current user from `SecurityContextHolder`, not request parameters.

- [ ] **Step 5: Add server-level authentication integration test**

In `meridian-server`, create `AuthenticationFlowIntegrationTests` with MySQL Testcontainers and these assertions:

```text
1. unauthenticated /api/me/profile returns unified 401 AUTH_1002
2. initial admin login succeeds and sets HttpOnly refresh cookie
3. wrong password returns 400 AUTH_1001
4. /api/me/profile with Bearer token returns id/username/nickname/roles
5. /api/me/menus returns workbench and profile tree
6. /api/me/permissions contains profile:view
7. refresh requires X-Meridian-Refresh and rotates cookie
8. reused old refresh cookie returns AUTH_1004
9. logout revokes refresh and clears cookie
10. after disabling user in DB, valid Access Token returns 401
```

Use unique MySQL containers and explicit initial admin password properties.

- [ ] **Step 6: Verify full backend**

Run:

```bash
cd backend && ./mvnw verify
git diff --check
```

- [ ] **Step 7: Commit**

```bash
git add backend
git commit -m "feat: wire Meridian security and current user APIs"
```

---

### Task 7: Frontend Auth API, Stores, and Refresh Interceptor

**Files:**
- Create: `frontend/src/api/auth.ts`
- Create: `frontend/src/api/me.ts`
- Create: `frontend/src/stores/auth-store.ts`
- Create: `frontend/src/stores/user-store.ts`
- Create: `frontend/src/stores/permission-store.ts`
- Modify: `frontend/src/api/http.ts`
- Test: `auth.test.ts`, `me.test.ts`, `auth-store.test.ts`, `permission-store.test.ts`, `http.test.ts`

**Interfaces:**
- `login(request): Promise<LoginResponse>`
- `refresh(): Promise<RefreshResponse>`
- `logout(): Promise<void>`
- `loadProfile(): Promise<ProfileResponse>`
- `loadMenus(): Promise<MenuNode[]>`
- `loadPermissions(): Promise<string[]>`

- [ ] **Step 1: Define frontend types**

Add to `api/types.ts`:

```typescript
export interface TokenUser {
  id: string;
  username: string;
  nickname: string;
  roles: string[];
}

export interface LoginResponse {
  accessToken: string;
  expiresIn: number;
  user: TokenUser;
}

export type RefreshResponse = LoginResponse;

export interface ProfileResponse {
  id: string;
  username: string;
  nickname: string;
  roles: string[];
}

export interface MenuNode {
  id: string;
  parentId: string | null;
  name: string;
  type: number;
  routePath: string;
  componentKey: string;
  icon: string | null;
  sort: number;
  visible: boolean;
  children: MenuNode[];
}
```

- [ ] **Step 2: Implement API modules**

`auth.ts`:

```typescript
import { http } from './http';
import { unwrapRequiredResult } from '@/lib/result';
import type { ApiResult, LoginResponse, RefreshResponse } from './types';

export async function login(username: string, password: string): Promise<LoginResponse> {
  const response = await http.post<ApiResult<LoginResponse>>('/auth/login', { username, password });
  return unwrapRequiredResult(response.data);
}

export async function refresh(): Promise<RefreshResponse> {
  const response = await http.post<ApiResult<RefreshResponse>>(
    '/auth/refresh',
    undefined,
    { headers: { 'X-Meridian-Refresh': '1' } },
  );
  return unwrapRequiredResult(response.data);
}

export async function logout(): Promise<void> {
  await http.post('/auth/logout', undefined, {
    headers: { 'X-Meridian-Refresh': '1' },
  });
}
```

Use a shared imported `ApiResult` rather than duplicating it.

Implement `me.ts` with required-result unwrapping.

- [ ] **Step 3: Implement stores**

`auth-store.ts`:

```typescript
export const useAuthStore = defineStore('auth', () => {
  const accessToken = ref<string | null>(null);
  const expiresAt = ref<number | null>(null);

  function setSession(value: LoginResponse | RefreshResponse) {
    accessToken.value = value.accessToken;
    expiresAt.value = Date.now() + value.expiresIn * 1000;
  }

  function clearSession() {
    accessToken.value = null;
    expiresAt.value = null;
  }

  const isAuthenticated = computed(() => Boolean(accessToken.value));

  return { accessToken, expiresAt, isAuthenticated, setSession, clearSession };
});
```

`user-store.ts` stores the current `TokenUser` or `ProfileResponse`.

`permission-store.ts` stores menus, permissions, role codes, and loaded flags.

- [ ] **Step 4: Implement refresh interceptor**

`http.ts` must:

```text
use auth-store access token request interceptor
on 401:
  if original request is /auth/login or /auth/refresh -> reject normally
  if refresh already running -> await same in-flight promise
  otherwise start refresh
  replace access token and retry original request once
  if refresh fails -> clear stores and redirect /login
on 403:
  reject normalized permission error
```

Use an Axios interceptor module that accepts the router as an optional dependency to avoid circular imports.

- [ ] **Step 5: Verify frontend units**

Run:

```bash
cd frontend && pnpm test && pnpm typecheck
```

- [ ] **Step 6: Commit**

```bash
git add frontend/src
git commit -m "feat: add Meridian frontend authentication state"
```

---

### Task 8: Login Page, Router Guards, and Logout

**Files:**
- Modify: `frontend/src/router/index.ts`
- Create: `frontend/src/router/guards.ts`
- Modify: `frontend/src/modules/auth/LoginPage.vue`
- Modify: `frontend/src/layouts/AppShell.vue`
- Test: `guards.test.ts`
- Test: `LoginPage.test.ts`

**Interfaces:**
- Produces unauthenticated route `/login`.
- Protects all non-public routes.
- Produces logout action from App Shell.
- Maps `componentKey` to local Vue components.

- [ ] **Step 1: Write failing guard tests**

Cases:

```text
1. unauthenticated visit to / redirects to /login with redirect query
2. authenticated visit to /login redirects to /
3. authenticated user loads profile, menus, permissions once
4. load failure clears session and redirects /login
5. component mapping falls back to WorkbenchPage
```

- [ ] **Step 2: Implement router guard**

```typescript
export async function authGuard(to: RouteLocationNormalized): Promise<boolean | string> {
  const auth = useAuthStore();
  const permissions = usePermissionStore();

  if (to.path === '/login') {
    return auth.isAuthenticated ? { path: '/' } : true;
  }

  if (!auth.isAuthenticated) {
    return { path: '/login', query: { redirect: to.fullPath } };
  }

  if (!permissions.loaded) {
    await permissions.loadCurrentUser();
  }

  return true;
}
```

Register the guard in `createMeridianRouter`.

- [ ] **Step 3: Implement login page**

Login page must:

```text
show username/password labels and inputs
disable submit while loading
call auth-store login
store user summary
load profile/menus/permissions
show backend error message
redirect to redirect query or /
```

Use a `errorMessage` ref and no browser alert.

- [ ] **Step 4: Add App Shell user menu and logout**

App Shell must show:

```text
current nickname or username
退出登录 button
```

Logout action:

```text
call auth API best-effort
clear all auth/user/permission stores
navigate /login
```

- [ ] **Step 5: Verify frontend**

Run:

```bash
cd frontend && pnpm test && pnpm typecheck && pnpm build
```

- [ ] **Step 6: Commit**

```bash
git add frontend/src
git commit -m "feat: add Meridian login guard and logout"
```

---

### Task 9: Documentation and Acceptance Hardening

**Files:**
- Modify: `README.md`
- Modify: `docs/superpowers/specs/2026-11-22-meridian-framework-design.md`
- Create: `docs/authentication.md`
- Modify: `.github/workflows/ci.yml` only if a new explicit test property is required

**Interfaces:**
- Produces documented local login and token behavior.
- Produces production security checklist.

- [ ] **Step 1: Write authentication documentation**

`docs/authentication.md` must cover:

```text
initial administrator setup
login endpoint
access token lifetime
refresh cookie
X-Meridian-Refresh header
logout behavior
current user endpoints
JWT claims
why permissions are not stored in JWT
disabled-user behavior
production environment variables
local testing credentials handling
```

- [ ] **Step 2: Update README**

Add:

```markdown
## Authentication

See [docs/authentication.md](docs/authentication.md).

Local login:

1. Set `MERIDIAN_INITIAL_ADMIN_USERNAME` and `MERIDIAN_INITIAL_ADMIN_PASSWORD` in `.env`.
2. Start MySQL and backend.
3. Open http://localhost:5173/login.
4. Sign in with the configured initial administrator.
```

- [ ] **Step 3: Run focused security review checks**

Check:

```bash
grep -R "password" backend/meridian-server/src/main/resources
grep -R "APP_SECURITY_JWT_SECRET" .
grep -R "meridian_refresh_token" .
```

Expected:

- no plaintext initial password committed;
- production secret has no default;
- refresh token is only logged as a name, never a value.

- [ ] **Step 4: Commit**

```bash
git add README.md docs .github/workflows/ci.yml
git commit -m "docs: document Meridian authentication"
```

---

### Task 10: Full Milestone Verification

**Files:**
- No new source files unless a verification defect requires a focused fix.

**Interfaces:**
- Produces a green full backend/frontend verification and clean Git tree.

- [ ] **Step 1: Run backend verification**

```bash
cd backend && ./mvnw verify
```

Expected:

```text
all 9 modules SUCCESS
security primitive tests pass
system read-model tests pass
auth service tests pass
server authentication flow integration test passes
```

- [ ] **Step 2: Run frontend verification**

```bash
cd frontend && pnpm install --frozen-lockfile && pnpm test && pnpm typecheck && pnpm build
```

Expected:

```text
all Vitest files pass
vue-tsc reports no errors
Vite build succeeds
```

- [ ] **Step 3: Verify live dev flow**

Run:

```bash
make db-up
make backend
```

In another terminal:

```bash
cd frontend && pnpm dev
```

Manual verification:

```text
1. open /login while logged out
2. enter wrong password and see unified backend error
3. enter configured initial admin credentials
4. land on workbench
5. reload page and remain authenticated
6. call logout
7. return to /login
```

- [ ] **Step 4: Final repository checks**

```bash
git diff --check
git status --short
```

Expected:

```text
no whitespace errors
clean working tree
```

- [ ] **Step 5: Commit any focused verification fixes**

If verification exposes a defect, fix it in the smallest possible commit:

```bash
git add <focused-files>
git commit -m "fix: harden Meridian authentication verification"
```

If no defect exists, do not create an empty commit.

---

## Milestone 2 Acceptance Checklist

- [ ] V2 auth seed migration runs after V1.
- [ ] Default admin is initialized only in dev and only when user table is empty.
- [ ] Initial admin password is environment-provided and validated.
- [ ] Login rejects unknown user, wrong password, and disabled user with correct stable errors.
- [ ] Login sets HttpOnly refresh cookie.
- [ ] Login response contains Bearer access token, expiry, and user summary.
- [ ] `/api/me/profile` requires authentication.
- [ ] `/api/me/menus` returns authorized menu tree.
- [ ] `/api/me/permissions` returns authorized permission codes.
- [ ] Access Token does not contain roles or permissions.
- [ ] Disabled user with a signed Access Token receives 401.
- [ ] Refresh requires `X-Meridian-Refresh`.
- [ ] Refresh rotates token and cookie.
- [ ] Reused refresh token is rejected.
- [ ] Logout revokes refresh token and clears cookie.
- [ ] Frontend keeps access token in memory.
- [ ] Frontend refresh interceptor retries only once.
- [ ] Concurrent 401s share one refresh request.
- [ ] Router guard protects non-public routes.
- [ ] Login page shows backend errors without browser alerts.
- [ ] App Shell supports logout.
- [ ] Full backend verification passes.
- [ ] Full frontend verification passes.
- [ ] Authentication documentation is complete.
- [ ] Final Git tree is clean.

## Self-Review Result

- Preflight correction: `meridian-module-system` must depend on `meridian-platform-security` because it implements `AuthUserLoader` and `PermissionProvider`.
- Preflight correction: `AuthController` parameter examples now use `httpRequest` / `httpResponse`, avoiding Java duplicate-parameter errors.
- Preflight correction: Task 3 tests and entity field lists are explicit; SQL filtering is verified through the Task 6 MySQL integration test rather than mocked mapper assumptions.
- Preflight correction: refresh cookie configuration is isolated in `RefreshCookieProperties`; Java 17-forbidden `List.getFirst()` calls were replaced with `get(0)`.
- Preflight correction: `JwtClaimsSet` is included directly in the `JwtTokenService` import list.
- This plan implements Milestone 2 only. User/role/menu management CRUD, complete RBAC UI, OAuth2/SSO, MFA, password reset, and AI workbench features remain outside scope.
- The task interfaces form one dependency chain: security primitives → system read model → seed/initializer → auth endpoints → Spring Security wiring → frontend state/router.
- Tests are specified at every layer, including a real MySQL integration flow for login, refresh, logout, current user, and disabled users.
- The plan preserves the confirmed response contract: numeric success `0`, stable string errors, and nullable successful data.
