package com.meridian.server;

import com.fasterxml.jackson.databind.JsonNode;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.time.Instant;
import java.util.UUID;
import java.util.stream.Collectors;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import com.meridian.platform.security.config.JwtProperties;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.web.servlet.ResultMatcher;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.instanceOf;
import static org.mockito.ArgumentMatchers.any;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.flyway.enabled=true",
        "spring.flyway.community-db-support-enabled=true",
        "meridian.security.initial-admin.enabled=true",
        "meridian.security.initial-admin.username=flow-admin",
        "meridian.security.initial-admin.password=flow-admin-password-123"
})
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@Testcontainers
class AuthenticationFlowIntegrationTests {
    private static final com.fasterxml.jackson.databind.ObjectMapper JSON =
            new com.fasterxml.jackson.databind.ObjectMapper();
    @Container
    static MySQLContainer<?> mysql = new MySQLContainer<>("mysql:8.0")
            .withDatabaseName("meridian_authentication_flow")
            .withUsername("meridian")
            .withPassword("meridian-test-password");

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", mysql::getJdbcUrl);
        registry.add("spring.datasource.username", mysql::getUsername);
        registry.add("spring.datasource.password", mysql::getPassword);
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private JwtProperties jwtProperties;

    @Test
    void refreshPreflightUsesSecurityCorsConfigurationForCredentialAuth() throws Exception {
        mockMvc.perform(options("/api/auth/refresh")
                        .header("Origin", "http://localhost:5173")
                        .header("Access-Control-Request-Method", "POST")
                        .header("Access-Control-Request-Headers", "x-meridian-refresh"))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
                        .string("Access-Control-Allow-Origin", "http://localhost:5173"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
                        .string("Access-Control-Allow-Credentials", "true"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
                        .string("Access-Control-Allow-Headers", "x-meridian-refresh"));
    }

    @Test
    void repeatedFailedLoginsAreThrottledWithAuth1007() throws Exception {
        String username = "throttled-user-" + java.util.UUID.randomUUID();
        String clientIp = "198.51.100.77";

        for (int attempt = 0; attempt < 5; attempt++) {
            mockMvc.perform(post("/api/auth/login")
                            .header("X-Real-IP", clientIp)
                            .contentType(MediaType.APPLICATION_JSON)
                            .accept(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"username":"%s","password":"wrong-password"}
                                    """.formatted(username)))
                    .andExpect(status().isBadRequest())
                    .andExpect(unifiedError("AUTH_1001", "Invalid username or password"));
        }

        mockMvc.perform(post("/api/auth/login")
                        .header("X-Real-IP", clientIp)
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"%s","password":"wrong-password"}
                                """.formatted(username)))
                .andExpect(status().isTooManyRequests())
                .andExpect(unifiedError("AUTH_1007", "Too many failed login attempts"));
    }

    @Test
    void authenticationFlowCoversLoginRefreshCurrentUserAndRevocation() throws Exception {
        // 1. Unauthenticated current-user requests receive the unified security error.
        mockMvc.perform(get("/api/me/profile").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(unifiedError("AUTH_1002", "Authentication required"));

        // 2. The explicitly configured initial administrator can log in and receives an HttpOnly cookie.
        MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"flow-admin","password":"flow-admin-password-123"}
                                """))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.data.expiresIn").value(7200))
                .andExpect(jsonPath("$.data.user.id").value(instanceOf(String.class)))
                .andExpect(jsonPath("$.data.user.username").value("flow-admin"))
                .andExpect(jsonPath("$.data.user.nickname").value("System Administrator"))
                .andExpect(jsonPath("$.data.user.roles[0]").value("SUPER_ADMIN"))
                .andExpect(headerContainsIgnoreCase("Set-Cookie", "meridian_refresh_token="))
                .andExpect(headerContainsIgnoreCase("Set-Cookie", "HttpOnly"))
                .andExpect(headerContainsIgnoreCase("Set-Cookie", "SameSite=Strict"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie().maxAge("meridian_refresh_token", 604800))
                .andReturn();
        String accessToken = readString(loginResult, "$.data.accessToken");
        String firstRefreshCookie = cookie(loginResult, "meridian_refresh_token");

        // 3. A wrong password returns AUTH_1001 as a bad-request contract.
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"flow-admin","password":"wrong-password"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(unifiedError("AUTH_1001", "Invalid username or password"));

        // 4. A Bearer token loads the current profile from the security context.
        mockMvc.perform(get("/api/me/profile")
                        .accept(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.id").value(instanceOf(String.class)))
                .andExpect(jsonPath("$.data.username").value("flow-admin"))
                .andExpect(jsonPath("$.data.nickname").value("System Administrator"))
                .andExpect(jsonPath("$.data.roles[0]").value("SUPER_ADMIN"));

        // 5. Menus are the seeded workbench/profile/system navigation trees.
        mockMvc.perform(get("/api/me/menus")
                        .accept(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(3)))
                .andExpect(jsonPath("$.data[0].id").value(instanceOf(String.class)))
                .andExpect(jsonPath("$.data[0].name").value("工作台"))
                .andExpect(jsonPath("$.data[0].routePath").value("/"))
                .andExpect(jsonPath("$.data[1].name").value("个人中心"))
                .andExpect(jsonPath("$.data[1].children[0].name").value("查看个人中心"))
                .andExpect(jsonPath("$.data[2].name").value("系统管理"))
                .andExpect(jsonPath("$.data[2].children[1].name").value("角色管理"));

        // 6. The current permission endpoint reads live authorization data for the UI.
        mockMvc.perform(get("/api/me/permissions")
                        .accept(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").value(hasItem("profile:self:view")));

        // 7. Refresh has both a confirmation-header rule and cookie rotation.
        mockMvc.perform(post("/api/auth/refresh")
                        .accept(MediaType.APPLICATION_JSON)
                        .cookie(new jakarta.servlet.http.Cookie("meridian_refresh_token", firstRefreshCookie)))
                .andExpect(status().isForbidden())
                .andExpect(unifiedError("AUTH_1006", "Refresh confirmation is required"));

        MvcResult refreshResult = mockMvc.perform(post("/api/auth/refresh")
                        .accept(MediaType.APPLICATION_JSON)
                        .header("X-Meridian-Refresh", "1")
                        .cookie(new jakarta.servlet.http.Cookie("meridian_refresh_token", firstRefreshCookie)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.data.user.username").value("flow-admin"))
                .andExpect(headerContainsIgnoreCase("Set-Cookie", "meridian_refresh_token="))
                .andExpect(headerContainsIgnoreCase("Set-Cookie", "HttpOnly"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie().maxAge("meridian_refresh_token", 604800))
                .andReturn();
        String secondRefreshCookie = cookie(refreshResult, "meridian_refresh_token");
        assertThat(secondRefreshCookie).isNotEqualTo(firstRefreshCookie);

        // 8. Reusing the rotated cookie is rejected.
        mockMvc.perform(post("/api/auth/refresh")
                        .accept(MediaType.APPLICATION_JSON)
                        .header("X-Meridian-Refresh", "1")
                        .cookie(new jakarta.servlet.http.Cookie("meridian_refresh_token", firstRefreshCookie)))
                .andExpect(status().isUnauthorized())
                .andExpect(unifiedError("AUTH_1004", "Invalid refresh token"));

        // 9. Logout revokes the current token and clears the cookie.
        MvcResult logoutResult = mockMvc.perform(post("/api/auth/logout")
                        .accept(MediaType.APPLICATION_JSON)
                        .header("X-Meridian-Refresh", "1")
                        .cookie(new jakarta.servlet.http.Cookie("meridian_refresh_token", secondRefreshCookie)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data").doesNotExist())
                .andExpect(jsonPath("$.traceId").doesNotExist())
                .andReturn();
        Integer unrevokedTokens = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sys_refresh_token WHERE revoked_at IS NULL", Integer.class);
        assertThat(unrevokedTokens).isZero();
        String clearedCookie = Arrays.stream(logoutResult.getResponse().getCookies())
                .filter(cookie -> cookie.getName().equals("meridian_refresh_token"))
                .map(jakarta.servlet.http.Cookie::getValue)
                .collect(Collectors.joining());
        assertThat(clearedCookie).isEmpty();

        // 10. A still-valid JWT remains authenticated, while current-state queries filter the disabled user.
        jdbcTemplate.update("UPDATE sys_user SET status = 0 WHERE username = ?", "flow-admin");
        mockMvc.perform(get("/api/me/permissions")
                        .accept(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data").isEmpty());
    }

    @Test
    void legacyAccessTokenWithoutAuthoritiesIsRejected() throws Exception {
        String legacyToken = legacyAccessToken();

        mockMvc.perform(get("/api/me/permissions")
                        .accept(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + legacyToken))
                .andExpect(status().isUnauthorized())
                .andExpect(unifiedError("AUTH_1002", "Authentication required"));
    }

    @Test
    void adminPasswordResetRevokesExistingRefreshTokens() throws Exception {
        jdbcTemplate.update("UPDATE sys_user SET status = 1 WHERE username = ?", "flow-admin");
        MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"flow-admin","password":"flow-admin-password-123"}
                                """))
                .andExpect(status().isOk())
                .andReturn();
        String accessToken = readString(loginResult, "$.data.accessToken");
        String oldRefreshCookie = cookie(loginResult, "meridian_refresh_token");
        Long userId = jdbcTemplate.queryForObject(
                "SELECT id FROM sys_user WHERE username = ?",
                Long.class,
                "flow-admin"
        );

        mockMvc.perform(patch("/api/system/users/{id}/password", userId)
                        .header("X-Meridian-Refresh", "1")
                        .header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON)
                        .content("""
                                {"password":"flow-admin-new-password-123"}
                                """))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/auth/refresh")
                        .header("X-Meridian-Refresh", "1")
                        .cookie(new jakarta.servlet.http.Cookie("meridian_refresh_token", oldRefreshCookie)))
                .andExpect(status().isUnauthorized())
                .andExpect(unifiedError("AUTH_1004", "Invalid refresh token"));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"flow-admin","password":"flow-admin-new-password-123"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty());
    }

    private String legacyAccessToken() {
        SecretKeySpec key = new SecretKeySpec(
                jwtProperties.secret().getBytes(StandardCharsets.UTF_8),
                "HmacSHA256"
        );
        NimbusJwtEncoder encoder = NimbusJwtEncoder.withSecretKey(key).build();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(jwtProperties.issuer())
                .subject("1")
                .id(UUID.randomUUID().toString())
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plus(jwtProperties.accessTokenTtlSeconds()))
                .claim("username", "flow-admin")
                .claim("token_use", "access")
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    private ResultMatcher unifiedError(String code, String message) {
        return result -> {
            JsonNode body = JSON.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
            if (!code.equals(body.path("code").asText())
                    || !message.equals(body.path("message").asText())
                    || !body.path("data").isNull()
                    || !body.path("traceId").isNull()) {
                throw new AssertionError("Unexpected unified error body: " + body);
            }
        };
    }

    private static ResultMatcher headerContainsIgnoreCase(String header, String fragment) {
        return result -> {
            boolean found = result.getResponse().getHeaders(header).stream()
                    .anyMatch(value -> value.toLowerCase().contains(fragment.toLowerCase()));
            if (!found) {
                throw new AssertionError("Missing " + fragment + " in " + header);
            }
        };
    }

    private String readString(MvcResult result, String jsonPath) throws Exception {
        JsonNode root = JSON.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
        String[] segments = jsonPath.replaceFirst("^\\$\\.", "").split("\\.");
        JsonNode node = root;
        for (String segment : segments) {
            node = node.path(segment);
        }
        assertThat(node.isTextual()).isTrue();
        return node.asText();
    }

    private String cookie(MvcResult result, String name) {
        return Arrays.stream(result.getResponse().getCookies())
                .filter(cookie -> cookie.getName().equals(name))
                .map(jakarta.servlet.http.Cookie::getValue)
                .findFirst()
                .orElseThrow(() -> new AssertionError("Missing cookie " + name));
    }
}
