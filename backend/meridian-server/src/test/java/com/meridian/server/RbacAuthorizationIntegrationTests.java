package com.meridian.server;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import jakarta.servlet.http.Cookie;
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
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.flyway.enabled=true",
        "spring.flyway.community-db-support-enabled=true",
        "meridian.security.initial-admin.enabled=true",
        "meridian.security.initial-admin.username=rbac-admin",
        "meridian.security.initial-admin.password=rbac-admin-synthetic-password-123"
})
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@Testcontainers
class RbacAuthorizationIntegrationTests {
    private static final long ORDINARY_USER_ID = 90_000L;
    private static final long RESTRICTED_ROLE_ID = 90_100L;
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Set<String> UNIFIED_RESPONSE_FIELDS = Set.of(
            "code", "message", "data", "traceId"
    );
    private static final Set<String> ALL_SEEDED_PERMISSIONS = Set.of(
            "profile:self:view",
            "profile:self:update",
            "system:user:list",
            "system:user:create",
            "system:user:update",
            "system:user:delete",
            "system:user:assign-role",
            "system:user:reset-password",
            "system:role:list",
            "system:role:create",
            "system:role:update",
            "system:role:delete",
            "system:role:assign-menu",
            "system:menu:list",
            "system:menu:create",
            "system:menu:update",
            "system:menu:delete",
            "system:org:list",
            "system:org:create",
            "system:org:update",
            "system:org:delete",
            "profile:self:change-password",
            "system:config:list",
            "system:config:update",
            "system:login-log:list",
            "system:operation-log:list",
            "system:dict:list",
            "system:dict:create",
            "system:dict:update",
            "system:dict:delete",
            "system:dict-item:list",
            "system:dict-item:create",
            "system:dict-item:update",
            "system:dict-item:delete"
    );

    @Container
    static MySQLContainer<?> mysql = new MySQLContainer<>("mysql:8.0")
            .withDatabaseName("meridian_rbac_authorization")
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
    void insertJdbcFixtures() {
        ordinaryUsername = "rbac-user-" + UUID.randomUUID();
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
                "RBAC Integration User",
                ordinaryUsername + "@example.com",
                "13812345678"
        );
        jdbcTemplate.update(
                """
                INSERT INTO sys_role(id, name, code, description, status, deleted)
                VALUES (?, ?, ?, ?, 1, 0)
                """,
                RESTRICTED_ROLE_ID,
                "RBAC集成角色",
                "INTEGRATION_RBAC",
                "Role created by the RBAC integration fixture"
        );
        jdbcTemplate.update(
                """
                INSERT INTO sys_user_role(id, user_id, role_id)
                VALUES (?, ?, 2)
                """,
                90_200L,
                ORDINARY_USER_ID
        );
    }

    @Test
    void rbacAuthorizationCoversSeededAdministrationAndRuntimeAssignments() throws Exception {
        String adminToken = login("rbac-admin", "rbac-admin-synthetic-password-123");
        MvcResult ordinaryLoginResult = loginResult(ordinaryUsername, ordinaryPassword);
        String ordinaryToken = data(ordinaryLoginResult).path("accessToken").asText();

        // SUPER_ADMIN receives every visible seeded navigation node, including all system pages.
        MvcResult adminMenusResult = getJson("/api/me/menus", adminToken)
                .andExpect(status().isOk())
                .andExpect(successContract())
                .andReturn();
        JsonNode adminMenus = data(adminMenusResult);
        assertThat(childIds(adminMenus)).containsExactly("1", "2", "100");
        assertThat(childIds(findMenu(adminMenus, "1").path("children"))).isEmpty();
        assertThat(childIds(findMenu(adminMenus, "2").path("children"))).containsExactly("3", "4", "5");
        assertThat(childIds(findMenu(adminMenus, "100").path("children")))
                .containsExactly("101", "102", "103", "104", "115", "116", "117", "118");
        assertThat(childIds(findMenu(adminMenus, "115").path("children"))).containsExactly("150");
        assertThat(childIds(findMenu(adminMenus, "118").path("children")))
                .containsExactly("151", "152", "153", "154", "155", "156", "157");
        assertThat(childIds(findMenu(adminMenus, "101").path("children"))).containsExactly("110", "111", "112", "113", "114");
        assertThat(childIds(findMenu(adminMenus, "102").path("children"))).containsExactly("120", "121", "122", "123");
        assertThat(childIds(findMenu(adminMenus, "103").path("children"))).containsExactly("130", "131", "132");
        assertThat(childIds(findMenu(adminMenus, "104").path("children"))).containsExactly("140", "141", "142");
        assertThat(findMenu(adminMenus, "1").path("permission").isNull()).isTrue();
        assertThat(findMenu(adminMenus, "3").path("permission").asText()).isEqualTo("profile:self:view");
        assertThat(findMenu(adminMenus, "101").path("permission").asText()).isEqualTo("system:user:list");
        assertThat(findMenu(adminMenus, "115").path("routePath").asText()).isEqualTo("/system/configs");
        assertThat(findMenu(adminMenus, "116").path("routePath").asText()).isEqualTo("/system/login-logs");
        assertThat(findMenu(adminMenus, "117").path("routePath").asText()).isEqualTo("/system/operation-logs");
        assertThat(findMenu(adminMenus, "118").path("routePath").asText()).isEqualTo("/system/dicts");

        // The built-in USER role is view-only for profile data in Milestone 3.
        MvcResult ordinaryBaselinePermissionsResult = getJson("/api/me/permissions", ordinaryToken)
                .andExpect(status().isOk())
                .andExpect(successContract())
                .andReturn();
        assertThat(toSet(data(ordinaryBaselinePermissionsResult)))
                .isEqualTo(Set.of("profile:self:view"));

        // SUPER_ADMIN permissions are closed over an independent expected set of seeded codes.
        MvcResult adminPermissionsResult = getJson("/api/me/permissions", adminToken)
                .andExpect(status().isOk())
                .andExpect(successContract())
                .andReturn();
        assertThat(toSet(data(adminPermissionsResult))).isEqualTo(ALL_SEEDED_PERMISSIONS);

        // The V5 seed must preserve the explicit SUPER_ADMIN grant for the change-password action.
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sys_role_menu WHERE role_id = 1 AND menu_id = 5",
                Long.class
        )).isEqualTo(1L);

        // V7 seeds the built-in role data-scope values.
        Map<String, Integer> roleDataScopes = jdbcTemplate.query(
                "SELECT code, data_scope FROM sys_role WHERE deleted = 0",
                (resultSet, rowNum) -> Map.entry(
                        resultSet.getString("code"),
                        resultSet.getInt("data_scope")
                )
        ).stream().collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
        assertThat(roleDataScopes)
                .containsEntry("SUPER_ADMIN", 1)
                .containsEntry("SYSTEM_ADMIN", 1)
                .containsEntry("USER", 4);

        // The user selector masks contact PII at the response boundary.
        MvcResult usersResult = getJson(
                        "/api/system/users?keyword=" + URLEncoder.encode(
                                ordinaryUsername,
                                StandardCharsets.UTF_8),
                        adminToken
                )
                .andExpect(status().isOk())
                .andExpect(successContract())
                .andReturn();
        JsonNode listedUser = findChildByField(data(usersResult).path("records"), "username", ordinaryUsername);
        assertThat(listedUser.path("email").asText()).isEqualTo("r***@example.com");
        assertThat(listedUser.path("phone").asText()).isEqualTo("138****5678");

        // Security rejects anonymous and under-privileged callers with the exact unified errors.
        getJson("/api/system/roles", null)
                .andExpect(status().isUnauthorized())
                .andExpect(exactUnifiedError("AUTH_1002", "Authentication required"));
        getJson("/api/system/roles", ordinaryToken)
                .andExpect(status().isForbidden())
                .andExpect(exactUnifiedError("AUTH_1003", "Permission denied"));

        // The API adds omitted ancestors before replacing role-menu links.
        putJson(
                        "/api/system/roles/" + RESTRICTED_ROLE_ID + "/menus",
                        adminToken,
                        """
                        {"menuIds":["3","102"]}
                        """
                )
                .andExpect(status().isOk())
                .andExpect(successContract())
                .andExpect(jsonPath("$.data").doesNotExist());
        getJson("/api/system/roles/" + RESTRICTED_ROLE_ID + "/menus", adminToken)
                .andExpect(status().isOk())
                .andExpect(successContract())
                .andExpect(jsonPath("$.data.roleId").value(String.valueOf(RESTRICTED_ROLE_ID)))
                .andExpect(jsonPath("$.data.menuIds[0]").value("3"))
                .andExpect(jsonPath("$.data.menuIds[1]").value("2"))
                .andExpect(jsonPath("$.data.menuIds[2]").value("100"))
                .andExpect(jsonPath("$.data.menuIds[3]").value("102"));

        // The API assigns the JDBC-created role to the JDBC-created ordinary user.
        putJson(
                        "/api/system/users/" + ORDINARY_USER_ID + "/roles",
                        adminToken,
                        """
                        {"roleIds":["%d"]}
                        """.formatted(RESTRICTED_ROLE_ID)
                )
                .andExpect(status().isOk())
                .andExpect(successContract())
                .andExpect(jsonPath("$.data").doesNotExist());
        getJson("/api/system/users/" + ORDINARY_USER_ID + "/roles", adminToken)
                .andExpect(status().isOk())
                .andExpect(successContract())
                .andExpect(jsonPath("$.data.userId").value(String.valueOf(ORDINARY_USER_ID)))
                .andExpect(jsonPath("$.data.roleIds[0]").value(String.valueOf(RESTRICTED_ROLE_ID)));

        // The ordinary user receives only assigned pages/actions plus their ancestor closure.
        MvcResult ordinaryMenusResult = getJson("/api/me/menus", ordinaryToken)
                .andExpect(status().isOk())
                .andExpect(successContract())
                .andReturn();
        JsonNode ordinaryMenus = data(ordinaryMenusResult);
        assertThat(childIds(ordinaryMenus)).containsExactly("2", "100");
        assertThat(childIds(findMenu(ordinaryMenus, "2").path("children"))).containsExactly("3");
        assertThat(childIds(findMenu(ordinaryMenus, "100").path("children"))).containsExactly("102");

        // The ordinary permission set contains exactly the two assigned permissions.
        MvcResult ordinaryPermissionsResult = getJson("/api/me/permissions", ordinaryToken)
                .andExpect(status().isOk())
                .andExpect(successContract())
                .andReturn();
        assertThat(toSet(data(ordinaryPermissionsResult)))
                .containsExactly("profile:self:view", "system:role:list");

        // The access token is an authorization snapshot. Runtime role assignment does not mutate it.
        getJson("/api/system/roles", ordinaryToken)
                .andExpect(status().isForbidden())
                .andExpect(exactUnifiedError("AUTH_1003", "Permission denied"));
        String refreshedOrdinaryToken = refresh(refreshToken(ordinaryLoginResult));
        getJson("/api/system/roles", refreshedOrdinaryToken)
                .andExpect(status().isOk())
                .andExpect(successContract())
                .andExpect(jsonPath("$.data[0].id").value("1"))
                .andExpect(jsonPath("$.data[0].code").value("SUPER_ADMIN"));
        getJson("/api/system/users", refreshedOrdinaryToken)
                .andExpect(status().isForbidden())
                .andExpect(exactUnifiedError("AUTH_1003", "Permission denied"));

        // Authentication remains valid until token expiry; business reads may independently filter the user.
        jdbcTemplate.update("UPDATE sys_user SET status = 0 WHERE id = ?", ORDINARY_USER_ID);
        getJson("/api/me/permissions", refreshedOrdinaryToken)
                .andExpect(status().isOk())
                .andExpect(successContract())
                .andExpect(jsonPath("$.data").isEmpty());
    }

    private String login(String username, String password) throws Exception {
        return data(loginResult(username, password)).path("accessToken").asText();
    }

    private MvcResult loginResult(String username, String password) throws Exception {
        return mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"%s","password":"%s"}
                                """.formatted(username, password)))
                .andExpect(status().isOk())
                .andExpect(successContract())
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty())
                .andReturn();
    }

    private String refreshToken(MvcResult loginResult) {
        Cookie cookie = loginResult.getResponse().getCookie("meridian_refresh_token");
        assertThat(cookie).isNotNull();
        return cookie.getValue();
    }

    private String refresh(String refreshToken) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/refresh")
                        .header("X-Meridian-Refresh", "1")
                        .cookie(new Cookie("meridian_refresh_token", refreshToken))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(successContract())
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty())
                .andReturn();
        return data(result).path("accessToken").asText();
    }

    private ResultActions getJson(String uri, String token) throws Exception {
        var request = get(uri).accept(MediaType.APPLICATION_JSON);
        if (token != null) {
            request = request.header("Authorization", "Bearer " + token);
        }
        return mockMvc.perform(request);
    }

    private ResultActions putJson(String uri, String token, String body) throws Exception {
        return mockMvc.perform(put(uri)
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON)
                .header("Authorization", "Bearer " + token)
                .content(body));
    }

    private static org.springframework.test.web.servlet.ResultMatcher successContract() {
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

    private static boolean hasExactUnifiedFieldNames(JsonNode root) {
        Set<String> fieldNames = new LinkedHashSet<>();
        root.fieldNames().forEachRemaining(fieldNames::add);
        return UNIFIED_RESPONSE_FIELDS.equals(fieldNames);
    }

    private static org.springframework.test.web.servlet.ResultMatcher exactUnifiedError(
            String code,
            String message
    ) {
        return result -> {
            JsonNode root = JSON.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
            if (!root.isObject()
                    || !hasExactUnifiedFieldNames(root)
                    || !root.path("code").isTextual()
                    || !root.path("code").asText().equals(code)
                    || !root.path("message").isTextual()
                    || !root.path("message").asText().equals(message)
                    || !root.has("data")
                    || !root.has("traceId")
                    || !root.path("data").isNull()
                    || !root.path("traceId").isNull()) {
                throw new AssertionError("Unexpected unified error body: " + root);
            }
            assertThat(result.getResponse().getContentType()).isNotNull();
            assertThat(result.getResponse().getContentType()).contains("application/json");
        };
    }

    private static JsonNode data(MvcResult result) throws Exception {
        return JSON.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .path("data");
    }

    private static JsonNode findMenu(JsonNode menus, String id) {
        JsonNode direct = childById(menus, id);
        if (!direct.isMissingNode()) {
            return direct;
        }
        for (JsonNode menu : menus) {
            JsonNode descendant = findMenu(menu.path("children"), id);
            if (!descendant.isMissingNode()) {
                return descendant;
            }
        }
        return com.fasterxml.jackson.databind.node.MissingNode.getInstance();
    }

    private static JsonNode childById(JsonNode menus, String id) {
        for (JsonNode menu : menus) {
            if (menu.path("id").asText().equals(id)) {
                return menu;
            }
        }
        return com.fasterxml.jackson.databind.node.MissingNode.getInstance();
    }

    private static JsonNode findChildByField(JsonNode values, String fieldName, String expectedValue) {
        for (JsonNode value : values) {
            if (value.path(fieldName).asText().equals(expectedValue)) {
                return value;
            }
        }
        return com.fasterxml.jackson.databind.node.MissingNode.getInstance();
    }

    private static List<String> childIds(JsonNode menus) {
        List<String> ids = new ArrayList<>();
        menus.forEach(menu -> ids.add(menu.path("id").asText()));
        return ids;
    }

    private static Set<String> toSet(JsonNode values) {
        Set<String> result = new LinkedHashSet<>();
        values.forEach(value -> result.add(value.asText()));
        return result;
    }
}
