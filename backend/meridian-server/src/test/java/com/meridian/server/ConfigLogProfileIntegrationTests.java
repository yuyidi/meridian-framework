package com.meridian.server;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.ResultMatcher;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.flyway.enabled=true",
        "spring.flyway.community-db-support-enabled=true",
        "meridian.security.initial-admin.enabled=true",
        "meridian.security.initial-admin.username=config-log-profile-admin",
        "meridian.security.initial-admin.password=config-log-profile-admin-password-123"
})
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@Testcontainers
class ConfigLogProfileIntegrationTests {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Set<String> UNIFIED_RESPONSE_FIELDS = Set.of(
            "code", "message", "data", "traceId"
    );
    private static final long ORDINARY_USER_ID = 91_000L;
    private static final long ORDINARY_USER_ROLE_ID = 91_100L;
    private static final long SUCCESS_LOGIN_LOG_ID = 91_200L;
    private static final long FAILED_LOGIN_LOG_ID = 91_201L;
    private static final LocalDateTime LOGIN_LOG_START = LocalDateTime.of(2026, 11, 24, 10, 0, 0);
    private static final LocalDateTime LOGIN_LOG_END = LocalDateTime.of(2026, 11, 24, 10, 5, 0);
    private static final String ADMIN_USERNAME = "config-log-profile-admin";
    private static final String ADMIN_PASSWORD = "config-log-profile-admin-password-123";

    @Container
    static MySQLContainer<?> mysql = new MySQLContainer<>("mysql:8.0")
            .withDatabaseName("meridian_config_log_profile")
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
    private PasswordEncoder passwordEncoder;

    private String ordinaryUsername;
    private String ordinaryPassword;

    @BeforeEach
    void insertFixtures() {
        ordinaryUsername = "clp-user-" + UUID.randomUUID();
        ordinaryPassword = UUID.randomUUID() + "-synthetic";
        jdbcTemplate.update(
                """
                INSERT INTO sys_user(
                    id, username, password_hash, nickname, email, phone, org_id, status, deleted
                )
                VALUES (?, ?, ?, ?, ?, ?, 1, 1, 0)
                """,
                ORDINARY_USER_ID,
                ordinaryUsername,
                passwordEncoder.encode(ordinaryPassword),
                "Config Log Profile User",
                ordinaryUsername + "@example.com",
                "13800009100"
        );
        jdbcTemplate.update(
                "INSERT INTO sys_user_role(id, user_id, role_id, created_at) VALUES (?, ?, 2, NOW())",
                ORDINARY_USER_ROLE_ID,
                ORDINARY_USER_ID
        );
        jdbcTemplate.update(
                """
                INSERT INTO sys_login_log(
                    id, username, user_id, login_result, failure_reason, ip, user_agent, login_at
                )
                VALUES
                    (?, ?, ?, 'SUCCESS', NULL, '192.0.2.80', 'CLP Integration Agent', ?),
                    (?, ?, NULL, 'FAILED', 'bad password', '192.0.2.81', 'CLP Integration Agent', ?)
                """,
                SUCCESS_LOGIN_LOG_ID,
                "clp-log-user",
                ORDINARY_USER_ID,
                LOGIN_LOG_START,
                FAILED_LOGIN_LOG_ID,
                "clp-log-user",
                LOGIN_LOG_END
        );
    }

    @Test
    void configLogsAndProfileIntegrationCoversNewApis() throws Exception {
        LoginSession admin = login(ADMIN_USERNAME, ADMIN_PASSWORD);
        LoginSession ordinary = login(ordinaryUsername, ordinaryPassword);

        unauthorizedConfigAndLogApisReturn403(ordinary);
        configApisCoverSeededListUpdateAndSecurityKeyRejection(admin);
        loginLogPageCoversLoginEventsAndFilters();
        mutatingSystemEndpointWritesOperationLog(admin);
        operationLogQueryFiltersByModuleActionTraceAndDate(admin);
        profileApisCoverUpdateAndCannotChangeIdentity(admin);
        passwordChangeCoversValidationHashRefreshRevocationAndOperationLog(admin);
    }

    private void unauthorizedConfigAndLogApisReturn403(LoginSession ordinary) throws Exception {
        getJson("/api/system/configs", ordinary.accessToken())
                .andExpect(status().isForbidden())
                .andExpect(exactUnifiedError("AUTH_1003", "Permission denied"));
        putJson(
                        "/api/system/configs",
                        ordinary.accessToken(),
                        """
                        {"configs":[{"configKey":"site.name","configValue":"Should Not Update"}]}
                        """
                )
                .andExpect(status().isForbidden())
                .andExpect(exactUnifiedError("AUTH_1003", "Permission denied"));
        getJson("/api/system/login-logs", ordinary.accessToken())
                .andExpect(status().isForbidden())
                .andExpect(exactUnifiedError("AUTH_1003", "Permission denied"));
        getJson("/api/system/operation-logs", ordinary.accessToken())
                .andExpect(status().isForbidden())
                .andExpect(exactUnifiedError("AUTH_1003", "Permission denied"));
    }

    private void configApisCoverSeededListUpdateAndSecurityKeyRejection(
            LoginSession admin
    ) throws Exception {
        MvcResult listResult = getOk("/api/system/configs", admin.accessToken())
                .andExpect(jsonPath("$.data").isArray())
                .andExpect(jsonPath("$.data.length()").value(2))
                .andReturn();
        JsonNode configs = data(listResult);
        assertThat(configs.get(0).path("configKey").asText()).isEqualTo("site.name");
        assertThat(configs.get(0).path("configValue").asText()).isEqualTo("Meridian Framework");
        assertThat(configs.get(1).path("configKey").asText()).isEqualTo("system.default-home");
        assertThat(configs.get(1).path("configValue").asText()).isEqualTo("/");

        putJsonWithTraceId(
                        "/api/system/configs",
                        admin.accessToken(),
                        """
                        {"configs":[{"configKey":"site.name","configValue":"Meridian Enterprise Framework"}]}
                        """,
                        "clp-config-trace"
                )
                .andExpect(status().isOk())
                .andExpect(successContract())
                .andExpect(jsonPath("$.data").doesNotExist());

        assertThat(jdbcTemplate.queryForObject(
                "SELECT config_value FROM sys_config WHERE config_key = 'site.name'",
                String.class
        )).isEqualTo("Meridian Enterprise Framework");

        putJson(
                        "/api/system/configs",
                        admin.accessToken(),
                        """
                        {"configs":[{"configKey":"token.access-token-ttl-seconds","configValue":"1"}]}
                        """
                )
                .andExpect(status().isBadRequest())
                .andExpect(exactUnifiedError(
                        "COMMON_0002",
                        "security-critical system configuration key is not editable: token.access-token-ttl-seconds"
                ));
    }

    private void loginLogPageCoversLoginEventsAndFilters() throws Exception {
        LoginSession admin = login(ADMIN_USERNAME, ADMIN_PASSWORD);

        MvcResult allLogsResult = getOk("/api/system/login-logs", admin.accessToken())
                .andReturn();
        assertThat(data(allLogsResult).path("total").asLong()).isPositive();

        MvcResult successResult = getOk(
                        "/api/system/login-logs?keyword=clp-log-user&result=SUCCESS"
                                + "&startTime=" + encode(LOGIN_LOG_START)
                                + "&endTime=" + encode(LOGIN_LOG_END),
                        admin.accessToken()
                )
                .andReturn();
        JsonNode successPage = data(successResult);
        assertThat(successPage.path("total").asLong()).isEqualTo(1);
        assertThat(successPage.path("records").get(0).path("id").asText())
                .isEqualTo(String.valueOf(SUCCESS_LOGIN_LOG_ID));
        assertThat(successPage.path("records").get(0).path("username").asText())
                .isEqualTo("clp-log-user");
        assertThat(successPage.path("records").get(0).path("loginResult").asText())
                .isEqualTo("SUCCESS");
        assertThat(successPage.path("records").get(0).path("ip").asText())
                .isEqualTo("192.0.2.80");

        MvcResult failedResult = getOk(
                        "/api/system/login-logs?keyword=clp-log-user&result=FAILED"
                                + "&startTime=" + encode(LOGIN_LOG_START)
                                + "&endTime=" + encode(LOGIN_LOG_END),
                        admin.accessToken()
                )
                .andReturn();
        JsonNode failedPage = data(failedResult);
        assertThat(failedPage.path("total").asLong()).isEqualTo(1);
        assertThat(failedPage.path("records").get(0).path("id").asText())
                .isEqualTo(String.valueOf(FAILED_LOGIN_LOG_ID));
        assertThat(failedPage.path("records").get(0).path("loginResult").asText())
                .isEqualTo("FAILED");
    }

    private void mutatingSystemEndpointWritesOperationLog(LoginSession admin) throws Exception {
        Integer operationLogCount = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*)
                FROM sys_operation_log
                WHERE module = '系统配置'
                  AND action = '更新配置'
                  AND method = 'PUT'
                  AND path = '/api/system/configs'
                  AND trace_id = 'clp-config-trace'
                """,
                Integer.class
        );
        assertThat(operationLogCount).isPositive();

        String requestParams = jdbcTemplate.queryForObject(
                """
                SELECT request_params
                FROM sys_operation_log
                WHERE trace_id = 'clp-config-trace'
                """,
                String.class
        );
        assertThat(requestParams).contains("site.name");
        assertThat(requestParams).contains("Meridian Enterprise Framework");
    }

    private void operationLogQueryFiltersByModuleActionTraceAndDate(
            LoginSession admin
    ) throws Exception {
        LocalDateTime start = LocalDateTime.now().minusMinutes(5);
        LocalDateTime end = LocalDateTime.now().plusMinutes(5);
        String uri = "/api/system/operation-logs?module=系统配置"
                + "&action=更新配置"
                + "&traceId=clp-config-trace"
                + "&startTime=" + encode(start)
                + "&endTime=" + encode(end);

        MvcResult result = getOk(uri, admin.accessToken()).andReturn();
        JsonNode page = data(result);
        assertThat(page.path("total").asLong()).isEqualTo(1);
        JsonNode record = page.path("records").get(0);
        assertThat(record.path("module").asText()).isEqualTo("系统配置");
        assertThat(record.path("action").asText()).isEqualTo("更新配置");
        assertThat(record.path("traceId").asText()).isEqualTo("clp-config-trace");
        assertThat(record.path("method").asText()).isEqualTo("PUT");
        assertThat(record.path("path").asText()).isEqualTo("/api/system/configs");
        assertThat(record.path("responseCode").asText()).isEqualTo("0");
    }

    private void profileApisCoverUpdateAndCannotChangeIdentity(LoginSession admin) throws Exception {
        MvcResult beforeResult = getOk("/api/me/profile", admin.accessToken()).andReturn();
        JsonNode before = data(beforeResult);
        assertThat(before.path("id").asText()).isEqualTo(admin.userId());
        assertThat(before.path("username").asText()).isEqualTo(ADMIN_USERNAME);
        assertThat(before.path("roles").get(0).asText()).isEqualTo("SUPER_ADMIN");

        MvcResult updateResult = putJson(
                        "/api/me/profile",
                        admin.accessToken(),
                        """
                        {"nickname":"Integration Administrator","email":"integration-admin@example.com","phone":"13900009100"}
                        """
                )
                .andExpect(status().isOk())
                .andExpect(successContract())
                .andReturn();
        JsonNode updated = data(updateResult);
        assertThat(updated.path("id").asText()).isEqualTo(admin.userId());
        assertThat(updated.path("username").asText()).isEqualTo(ADMIN_USERNAME);
        assertThat(updated.path("nickname").asText()).isEqualTo("Integration Administrator");
        assertThat(updated.path("email").asText()).isEqualTo("integration-admin@example.com");
        assertThat(updated.path("phone").asText()).isEqualTo("13900009100");
        assertThat(updated.path("roles").get(0).asText()).isEqualTo("SUPER_ADMIN");

        assertThat(jdbcTemplate.queryForObject(
                "SELECT nickname FROM sys_user WHERE username = ?",
                String.class,
                ADMIN_USERNAME
        )).isEqualTo("Integration Administrator");

        Integer profileOperationLogs = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*)
                FROM sys_operation_log
                WHERE module = '个人中心'
                  AND action = '更新资料'
                  AND method = 'PUT'
                  AND path = '/api/me/profile'
                """,
                Integer.class
        );
        assertThat(profileOperationLogs).isPositive();
    }

    private void passwordChangeCoversValidationHashRefreshRevocationAndOperationLog(
            LoginSession admin
    ) throws Exception {
        String oldRefreshCookie = admin.refreshCookie();

        patchJson(
                        "/api/me/password",
                        admin.accessToken(),
                        """
                        {"currentPassword":"wrong-current-password","newPassword":"new-password-12345"}
                        """
                )
                .andExpect(status().isBadRequest())
                .andExpect(exactUnifiedError("COMMON_0002", "Current password is incorrect"));

        String newPassword = "new-password-54321";
        patchJson(
                        "/api/me/password",
                        admin.accessToken(),
                        """
                        {"currentPassword":"%s","newPassword":"%s"}
                        """.formatted(ADMIN_PASSWORD, newPassword)
                )
                .andExpect(status().isOk())
                .andExpect(successContract())
                .andExpect(jsonPath("$.data").doesNotExist());

        String passwordHash = jdbcTemplate.queryForObject(
                "SELECT password_hash FROM sys_user WHERE username = ?",
                String.class,
                ADMIN_USERNAME
        );
        assertThat(passwordEncoder.matches(newPassword, passwordHash)).isTrue();
        assertThat(passwordEncoder.matches(ADMIN_PASSWORD, passwordHash)).isFalse();

        Integer unrevokedRefreshTokens = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sys_refresh_token WHERE user_id = ? AND revoked_at IS NULL",
                Integer.class,
                Long.valueOf(admin.userId())
        );
        assertThat(unrevokedRefreshTokens).isZero();

        mockMvc.perform(post("/api/auth/refresh")
                        .accept(MediaType.APPLICATION_JSON)
                        .header("X-Meridian-Refresh", "1")
                        .cookie(new jakarta.servlet.http.Cookie(
                                "meridian_refresh_token",
                                oldRefreshCookie
                        )))
                .andExpect(status().isUnauthorized())
                .andExpect(exactUnifiedError("AUTH_1004", "Invalid refresh token"));

        getJson("/api/me/profile", admin.accessToken())
                .andExpect(status().isOk())
                .andExpect(successContract());

        Integer passwordOperationLogs = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*)
                FROM sys_operation_log
                WHERE module = '个人中心'
                  AND action = '修改密码'
                  AND method = 'PATCH'
                  AND path = '/api/me/password'
                """,
                Integer.class
        );
        assertThat(passwordOperationLogs).isPositive();
    }

    private record LoginSession(String accessToken, String userId, String refreshCookie) {
    }

    private LoginSession login(String username, String password) throws Exception {
        MvcResult result = postJson("/api/auth/login", null, """
                        {"username":"%s","password":"%s"}
                        """.formatted(username, password))
                .andExpect(status().isOk())
                .andExpect(successContract())
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty())
                .andReturn();
        JsonNode body = data(result);
        return new LoginSession(
                body.path("accessToken").asText(),
                body.path("user").path("id").asText(),
                cookie(result, "meridian_refresh_token")
        );
    }

    private ResultActions getOk(String uri, String token) throws Exception {
        return getJson(uri, token)
                .andExpect(status().isOk())
                .andExpect(successContract());
    }

    private ResultActions getJson(String uri, String token) throws Exception {
        return perform(get(uri), token);
    }

    private ResultActions postJson(String uri, String token, String body) throws Exception {
        return performWithBody(post(uri), token, body);
    }

    private ResultActions putJson(String uri, String token, String body) throws Exception {
        return performWithBody(put(uri), token, body);
    }

    private ResultActions putJsonWithTraceId(
            String uri,
            String token,
            String body,
            String traceId
    ) throws Exception {
        MockHttpServletRequestBuilder request = put(uri)
                .requestAttr("traceId", traceId);
        return performWithBody(request, token, body);
    }

    private ResultActions patchJson(String uri, String token, String body) throws Exception {
        return performWithBody(patch(uri), token, body);
    }

    private ResultActions performWithBody(
            MockHttpServletRequestBuilder request,
            String token,
            String body
    ) throws Exception {
        request.accept(MediaType.APPLICATION_JSON)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body);
        return perform(request, token);
    }

    private ResultActions perform(MockHttpServletRequestBuilder request, String token) throws Exception {
        request.accept(MediaType.APPLICATION_JSON);
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        return mockMvc.perform(request);
    }

    private ResultMatcher successContract() {
        return result -> {
            JsonNode root = JSON.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
            if (!root.isObject()
                    || !hasExactUnifiedFieldNames(root)
                    || !root.path("code").isInt()
                    || root.path("code").asInt() != 0
                    || !root.path("message").isTextual()
                    || !root.path("message").asText().equals("success")
                    || !root.has("data")
                    || !root.has("traceId")
                    || !root.path("traceId").isNull()) {
                throw new AssertionError("Unexpected unified success body: " + root);
            }
        };
    }

    private ResultMatcher exactUnifiedError(String code, String message) {
        return result -> {
            JsonNode root = JSON.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
            if (!root.isObject()
                    || !hasExactUnifiedFieldNames(root)
                    || !root.path("code").isTextual()
                    || !root.path("code").asText().equals(code)
                    || !root.path("message").isTextual()
                    || !root.path("message").asText().equals(message)
                    || !root.has("data")
                    || !root.path("data").isNull()
                    || !root.has("traceId")
                    || !root.path("traceId").isNull()) {
                throw new AssertionError("Unexpected unified error body: " + root);
            }
        };
    }

    private boolean hasExactUnifiedFieldNames(JsonNode root) {
        Set<String> fieldNames = new LinkedHashSet<>();
        root.fieldNames().forEachRemaining(fieldNames::add);
        return UNIFIED_RESPONSE_FIELDS.equals(fieldNames);
    }

    private static JsonNode data(MvcResult result) throws Exception {
        return JSON.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .path("data");
    }

    private static String cookie(MvcResult result, String name) {
        return java.util.Arrays.stream(result.getResponse().getCookies())
                .filter(cookie -> cookie.getName().equals(name))
                .map(jakarta.servlet.http.Cookie::getValue)
                .findFirst()
                .orElseThrow(() -> new AssertionError("Missing cookie " + name));
    }

    private static String encode(LocalDateTime value) {
        return value.format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss"));
    }
}
