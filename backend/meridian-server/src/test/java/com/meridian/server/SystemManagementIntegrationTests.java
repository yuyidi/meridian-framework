package com.meridian.server;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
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
        "meridian.security.initial-admin.username=system-management-admin",
        "meridian.security.initial-admin.password=system-management-admin-synthetic-password-123"
})
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@Testcontainers
class SystemManagementIntegrationTests {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Set<String> UNIFIED_RESPONSE_FIELDS = Set.of(
            "code", "message", "data", "traceId"
    );
    private static final String ADMIN_USERNAME = "system-management-admin";
    private static final String ADMIN_PASSWORD = "system-management-admin-synthetic-password-123";

    @Container
    static MySQLContainer<?> mysql = new MySQLContainer<>("mysql:8.0")
            .withDatabaseName("meridian_system_management")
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

    @Test
    void systemManagementCoversProtectedCrudAndTransactionalRoleMenus() throws Exception {
        LoginSession admin = login(ADMIN_USERNAME, ADMIN_PASSWORD);

        MvcResult orgCreateResult = postOk(
                        "/api/system/orgs",
                        admin.accessToken(),
                        """
                        {"name":"System Integration Operations","parentId":"1","sort":500,"status":1,"remark":"Integration root"}
                        """
                )
                .andExpect(jsonPath("$.data.parentId").value("1"))
                .andExpect(jsonPath("$.data.name").value("System Integration Operations"))
                .andExpect(jsonPath("$.data.sort").value(500))
                .andExpect(jsonPath("$.data.status").value(1))
                .andExpect(jsonPath("$.data.remark").value("Integration root"))
                .andReturn();
        String parentId = data(orgCreateResult).path("id").asText();
        assertThat(parentId).isNotBlank();
        assertThat(data(orgCreateResult).path("path").asText()).isEqualTo("/1/" + parentId + "/");

        MvcResult orgChildCreateResult = postOk(
                        "/api/system/orgs",
                        admin.accessToken(),
                        """
                        {"name":"System Integration Child","parentId":"%s","sort":501,"status":1,"remark":"Integration child"}
                        """.formatted(parentId)
                )
                .andExpect(jsonPath("$.data.parentId").value(parentId))
                .andReturn();
        String childOrgId = data(orgChildCreateResult).path("id").asText();

        MvcResult orgListResult = getOk("/api/system/orgs", admin.accessToken()).andReturn();
        JsonNode listedParent = findNode(data(orgListResult), parentId);
        JsonNode listedChild = findNode(data(orgListResult), childOrgId);
        assertThat(listedParent.path("name").asText()).isEqualTo("System Integration Operations");
        assertThat(childIds(listedParent.path("children"))).containsExactly(childOrgId);
        assertThat(listedChild.path("parentId").asText()).isEqualTo(parentId);

        putOk(
                        "/api/system/orgs/" + parentId,
                        admin.accessToken(),
                        """
                        {"name":"System Integration Operations Updated","parentId":"1","sort":502,"status":1,"remark":"Integration root updated"}
                        """
                )
                .andExpect(jsonPath("$.data.id").value(parentId))
                .andExpect(jsonPath("$.data.parentId").value("1"))
                .andExpect(jsonPath("$.data.name").value("System Integration Operations Updated"))
                .andExpect(jsonPath("$.data.path").value("/1/" + parentId + "/"))
                .andExpect(jsonPath("$.data.sort").value(502))
                .andExpect(jsonPath("$.data.remark").value("Integration root updated"));

        deleteJson("/api/system/orgs/" + parentId, admin.accessToken())
                .andExpect(status().isBadRequest())
                .andExpect(exactUnifiedError("COMMON_0002", "Organization has child records"));

        MvcResult roleCreateResult = postOk(
                        "/api/system/roles",
                        admin.accessToken(),
                        """
                        {"name":"System Integration Role","code":"SYSTEM_MGMT_INTEGRATION","description":"Integration role","status":1}
                        """
                )
                .andExpect(jsonPath("$.data.code").value("SYSTEM_MGMT_INTEGRATION"))
                .andExpect(jsonPath("$.data.status").value(1))
                .andReturn();
        String roleId = data(roleCreateResult).path("id").asText();

        MvcResult roleListResult = getOk("/api/system/roles", admin.accessToken()).andReturn();
        JsonNode listedRole = findChildByField(data(roleListResult), "id", roleId);
        assertThat(listedRole.path("name").asText()).isEqualTo("System Integration Role");
        assertThat(listedRole.path("code").asText()).isEqualTo("SYSTEM_MGMT_INTEGRATION");
        assertThat(listedRole.path("dataScope").asText()).isEqualTo("SELF");

        putOk(
                        "/api/system/roles/" + roleId,
                        admin.accessToken(),
                        """
                        {"name":"System Integration Role Updated","description":"Integration role updated","status":1}
                        """
                )
                .andExpect(jsonPath("$.data.id").value(roleId))
                .andExpect(jsonPath("$.data.name").value("System Integration Role Updated"))
                .andExpect(jsonPath("$.data.code").value("SYSTEM_MGMT_INTEGRATION"))
                .andExpect(jsonPath("$.data.description").value("Integration role updated"));

        MvcResult menuCreateResult = postOk(
                        "/api/system/menus",
                        admin.accessToken(),
                        """
                        {"name":"Integration Menu","type":2,"parentId":"100","routePath":"/integration/system-management","componentKey":"integration/system-management","permission":null,"icon":null,"sort":510,"visible":true,"status":1,"remark":"Integration menu"}
                        """
                )
                .andExpect(jsonPath("$.data.parentId").value("100"))
                .andExpect(jsonPath("$.data.type").value(2))
                .andExpect(jsonPath("$.data.routePath").value("/integration/system-management"))
                .andExpect(jsonPath("$.data.componentKey").value("integration/system-management"))
                .andExpect(jsonPath("$.data.sort").value(510))
                .andExpect(jsonPath("$.data.visible").value(true))
                .andReturn();
        String menuId = data(menuCreateResult).path("id").asText();

        MvcResult menuListResult = getOk("/api/system/menus", admin.accessToken()).andReturn();
        JsonNode listedMenu = findNode(data(menuListResult), menuId);
        assertThat(listedMenu.path("name").asText()).isEqualTo("Integration Menu");

        putOk(
                        "/api/system/menus/" + menuId,
                        admin.accessToken(),
                        """
                        {"name":"Integration Menu Updated","type":2,"parentId":"100","routePath":"/integration/system-management","componentKey":"integration/system-management","permission":null,"icon":null,"sort":511,"visible":true,"status":1,"remark":"Integration menu updated"}
                        """
                )
                .andExpect(jsonPath("$.data.id").value(menuId))
                .andExpect(jsonPath("$.data.name").value("Integration Menu Updated"))
                .andExpect(jsonPath("$.data.sort").value(511))
                .andExpect(jsonPath("$.data.remark").value("Integration menu updated"));

        putOk(
                        "/api/system/roles/" + roleId + "/menus",
                        admin.accessToken(),
                        """
                        {"menuIds":["%s"]}
                        """.formatted(menuId)
                )
                .andExpect(jsonPath("$.data").doesNotExist());
        getOk("/api/system/roles/" + roleId + "/menus", admin.accessToken())
                .andExpect(jsonPath("$.data.roleId").value(roleId))
                .andExpect(jsonPath("$.data.menuIds[0]").value("100"))
                .andExpect(jsonPath("$.data.menuIds[1]").value(menuId));
        Set<Long> initialRoleMenus = queryRoleMenuIds(Long.valueOf(roleId));
        assertThat(initialRoleMenus).containsExactlyInAnyOrder(100L, Long.parseLong(menuId));

        createRoleMenuInsertFailureConstraint(Long.valueOf(roleId));
        try {
            putJson(
                            "/api/system/roles/" + roleId + "/menus",
                            admin.accessToken(),
                            """
                            {"menuIds":["%s","3"]}
                            """.formatted(menuId)
                    )
                    .andExpect(status().isInternalServerError())
                    .andExpect(exactUnifiedError("COMMON_0001", "System error"));
            assertThat(queryRoleMenuIds(Long.valueOf(roleId)))
                    .containsExactlyInAnyOrderElementsOf(initialRoleMenus);
        } finally {
            dropRoleMenuInsertFailureConstraint();
        }

        putOk(
                        "/api/system/roles/" + roleId + "/menus",
                        admin.accessToken(),
                        """
                        {"menuIds":["3"]}
                        """
                )
                .andExpect(jsonPath("$.data").doesNotExist());
        getOk("/api/system/roles/" + roleId + "/menus", admin.accessToken())
                .andExpect(jsonPath("$.data.roleId").value(roleId))
                .andExpect(jsonPath("$.data.menuIds[0]").value("3"))
                .andExpect(jsonPath("$.data.menuIds[1]").value("2"));
        assertThat(queryRoleMenuIds(Long.valueOf(roleId))).containsExactlyInAnyOrder(2L, 3L);

        MvcResult blockedParentCreateResult = postOk(
                        "/api/system/menus",
                        admin.accessToken(),
                        """
                        {"name":"Integration Blocked Directory","type":1,"parentId":"100","routePath":null,"componentKey":null,"permission":null,"icon":null,"sort":520,"visible":true,"status":1,"remark":"Blocked directory"}
                        """
                )
                .andExpect(jsonPath("$.data.type").value(1))
                .andReturn();
        String blockedParentMenuId = data(blockedParentCreateResult).path("id").asText();

        MvcResult blockedMenuCreateResult = postOk(
                        "/api/system/menus",
                        admin.accessToken(),
                        """
                        {"name":"Integration Blocked Page","type":2,"parentId":"%s","routePath":"/integration/system-management-blocked","componentKey":"integration/system-management-blocked","permission":null,"icon":null,"sort":521,"visible":true,"status":1,"remark":"Blocked page"}
                        """.formatted(blockedParentMenuId)
                )
                .andExpect(jsonPath("$.data.parentId").value(blockedParentMenuId))
                .andReturn();
        String blockedMenuId = data(blockedMenuCreateResult).path("id").asText();
        putOk(
                        "/api/system/roles/" + roleId + "/menus",
                        admin.accessToken(),
                        """
                        {"menuIds":["%s"]}
                        """.formatted(blockedMenuId)
                )
                .andExpect(jsonPath("$.data").doesNotExist());

        deleteJson("/api/system/menus/" + blockedParentMenuId, admin.accessToken())
                .andExpect(status().isBadRequest())
                .andExpect(exactUnifiedError("COMMON_0002", "Menu has child menus and cannot be deleted"));
        deleteJson("/api/system/menus/" + blockedMenuId, admin.accessToken())
                .andExpect(status().isBadRequest())
                .andExpect(exactUnifiedError("COMMON_0002", "Menu is assigned to roles and cannot be deleted"));

        // The current actor cannot disable or delete itself.
        patchJson(
                        "/api/system/users/" + admin.userId() + "/status",
                        admin.accessToken(),
                        """
                        {"status":0}
                        """
                )
                .andExpect(status().isBadRequest())
                .andExpect(exactUnifiedError("COMMON_0002", "A user cannot disable their own account"));
        deleteJson("/api/system/users/" + admin.userId(), admin.accessToken())
                .andExpect(status().isBadRequest())
                .andExpect(exactUnifiedError("COMMON_0002", "A user cannot delete their own account"));

        // A second SUPER_ADMIN still cannot disable or delete the built-in admin.
        String guardianUsername = uniqueUsername("system-integration-guardian");
        String guardianPassword = syntheticPassword("guardian-initial");
        postOk(
                        "/api/system/users",
                        admin.accessToken(),
                        """
                        {"username":"%s","nickname":"Integration Guardian","password":"%s","email":"%s@example.com","phone":"13900000001","orgId":"1","roleIds":["1"],"status":1,"remark":"Protection actor"}
                        """.formatted(guardianUsername, guardianPassword, guardianUsername)
                )
                .andExpect(jsonPath("$.data.username").value(guardianUsername))
                .andExpect(jsonPath("$.data.roleIds[0]").value("1"));
        LoginSession guardian = login(guardianUsername, guardianPassword);
        patchJson(
                        "/api/system/users/" + admin.userId() + "/status",
                        guardian.accessToken(),
                        """
                        {"status":0}
                        """
                )
                .andExpect(status().isBadRequest())
                .andExpect(exactUnifiedError("COMMON_0002", "Built-in admin cannot be disabled"));
        deleteJson("/api/system/users/" + admin.userId(), guardian.accessToken())
                .andExpect(status().isBadRequest())
                .andExpect(exactUnifiedError("COMMON_0002", "Built-in admin cannot be deleted"));
        MvcResult guardianListResult = getOk(
                        "/api/system/users?keyword=" + URLEncoder.encode(guardianUsername, StandardCharsets.UTF_8),
                        admin.accessToken()
                ).andReturn();
        String guardianUserId = findChildByField(
                data(guardianListResult).path("records"),
                "username",
                guardianUsername
        ).path("id").asText();
        deleteOk("/api/system/users/" + guardianUserId, admin.accessToken())
                .andExpect(jsonPath("$.data").doesNotExist());

        String username = uniqueUsername("system-integration-user");
        String initialPassword = syntheticPassword("user-initial");
        String email = username + "@example.com";
        MvcResult userCreateResult = postOk(
                        "/api/system/users",
                        admin.accessToken(),
                        """
                        {"username":"%s","nickname":"System Integration User","password":"%s","email":"%s","phone":"13812345678","orgId":"%s","roleIds":["%s"],"status":1,"remark":"Integration user"}
                        """.formatted(username, initialPassword, email, childOrgId, roleId)
                )
                .andExpect(jsonPath("$.data.username").value(username))
                .andExpect(jsonPath("$.data.email").value("s***@example.com"))
                .andExpect(jsonPath("$.data.phone").value("138****5678"))
                .andExpect(jsonPath("$.data.orgId").value(childOrgId))
                .andExpect(jsonPath("$.data.roleIds[0]").value(roleId))
                .andExpect(jsonPath("$.data.status").value(1))
                .andReturn();
        String userId = data(userCreateResult).path("id").asText();

        getOk("/api/system/users/" + userId, admin.accessToken())
                .andExpect(jsonPath("$.data.id").value(userId))
                .andExpect(jsonPath("$.data.username").value(username))
                .andExpect(jsonPath("$.data.nickname").value("System Integration User"))
                .andExpect(jsonPath("$.data.email").value("s***@example.com"))
                .andExpect(jsonPath("$.data.phone").value("138****5678"))
                .andExpect(jsonPath("$.data.orgId").value(childOrgId))
                .andExpect(jsonPath("$.data.roleIds[0]").value(roleId));

        putOk(
                        "/api/system/users/" + userId,
                        admin.accessToken(),
                        """
                        {"nickname":"System Integration User Updated","email":"%s","phone":"13887654321","orgId":"%s","roleIds":["%s"],"remark":"Integration user updated"}
                        """.formatted(email, childOrgId, roleId)
                )
                .andExpect(jsonPath("$.data.id").value(userId))
                .andExpect(jsonPath("$.data.nickname").value("System Integration User Updated"))
                .andExpect(jsonPath("$.data.email").value("s***@example.com"))
                .andExpect(jsonPath("$.data.phone").value("138****4321"))
                .andExpect(jsonPath("$.data.remark").value("Integration user updated"));

        MvcResult userListResult = getOk(
                        "/api/system/users?keyword=" + URLEncoder.encode(username, StandardCharsets.UTF_8)
                                        + "&status=1&page=1&size=10",
                        admin.accessToken()
                ).andReturn();
        JsonNode listedUser = findChildByField(
                data(userListResult).path("records"),
                "username",
                username
        );
        assertThat(listedUser.path("id").asText()).isEqualTo(userId);
        assertThat(listedUser.path("email").asText()).isEqualTo("s***@example.com");
        assertThat(listedUser.path("phone").asText()).isEqualTo("138****4321");

        deleteJson("/api/system/orgs/" + childOrgId, admin.accessToken())
                .andExpect(status().isBadRequest())
                .andExpect(exactUnifiedError("COMMON_0002", "Organization has active user records"));
        deleteJson("/api/system/roles/" + roleId, admin.accessToken())
                .andExpect(status().isBadRequest())
                .andExpect(exactUnifiedError("COMMON_0002", "Role is assigned to active users and cannot be deleted"));

        String oldPasswordHash = passwordHash(userId);
        String newPassword = syntheticPassword("user-reset");
        patchOk(
                        "/api/system/users/" + userId + "/password",
                        admin.accessToken(),
                        """
                        {"password":"%s"}
                        """.formatted(newPassword)
                )
                .andExpect(jsonPath("$.data").doesNotExist());
        String newPasswordHash = passwordHash(userId);
        assertThat(newPasswordHash).isNotEqualTo(oldPasswordHash);
        assertThat(newPasswordHash).startsWith("$2");

        postJson("/api/auth/login", null, """
                        {"username":"%s","password":"%s"}
                        """.formatted(username, initialPassword))
                .andExpect(status().isBadRequest())
                .andExpect(exactUnifiedError("AUTH_1001", "Invalid username or password"));
        LoginSession userSession = login(username, newPassword);
        getJson("/api/system/roles", userSession.accessToken())
                .andExpect(status().isForbidden())
                .andExpect(exactUnifiedError("AUTH_1003", "Permission denied"));

        deleteOk("/api/system/users/" + userId, admin.accessToken())
                .andExpect(jsonPath("$.data").doesNotExist());
        assertThat(jdbcTemplate.queryForObject(
                "SELECT deleted FROM sys_user WHERE id = ?",
                Integer.class,
                Long.valueOf(userId)
        )).isOne();

        deleteOk("/api/system/roles/" + roleId, admin.accessToken())
                .andExpect(jsonPath("$.data").doesNotExist());
        assertThat(jdbcTemplate.queryForObject(
                "SELECT deleted FROM sys_role WHERE id = ?",
                Integer.class,
                Long.valueOf(roleId)
        )).isOne();
        assertThat(queryRoleMenuIds(Long.valueOf(roleId))).isEmpty();

        deleteOk("/api/system/orgs/" + childOrgId, admin.accessToken())
                .andExpect(jsonPath("$.data").doesNotExist());
        deleteOk("/api/system/orgs/" + parentId, admin.accessToken())
                .andExpect(jsonPath("$.data").doesNotExist());
        assertThat(jdbcTemplate.queryForObject(
                "SELECT deleted FROM sys_org WHERE id = ?",
                Integer.class,
                Long.valueOf(parentId)
        )).isOne();

        deleteOk("/api/system/menus/" + blockedMenuId, admin.accessToken())
                .andExpect(jsonPath("$.data").doesNotExist());
        deleteOk("/api/system/menus/" + blockedParentMenuId, admin.accessToken())
                .andExpect(jsonPath("$.data").doesNotExist());
        deleteOk("/api/system/menus/" + menuId, admin.accessToken())
                .andExpect(jsonPath("$.data").doesNotExist());
        assertThat(jdbcTemplate.queryForObject(
                "SELECT deleted FROM sys_menu WHERE id = ?",
                Integer.class,
                Long.valueOf(menuId)
        )).isOne();
    }

    private record LoginSession(String accessToken, String userId) {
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
        return new LoginSession(body.path("accessToken").asText(), body.path("user").path("id").asText());
    }

    private ResultActions getOk(String uri, String token) throws Exception {
        return getJson(uri, token)
                .andExpect(status().isOk())
                .andExpect(successContract());
    }

    private ResultActions postOk(String uri, String token, String body) throws Exception {
        return postJson(uri, token, body)
                .andExpect(status().isOk())
                .andExpect(successContract());
    }

    private ResultActions putOk(String uri, String token, String body) throws Exception {
        return putJson(uri, token, body)
                .andExpect(status().isOk())
                .andExpect(successContract());
    }

    private ResultActions patchOk(String uri, String token, String body) throws Exception {
        return patchJson(uri, token, body)
                .andExpect(status().isOk())
                .andExpect(successContract());
    }

    private ResultActions deleteOk(String uri, String token) throws Exception {
        return deleteJson(uri, token)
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
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        return mockMvc.perform(request);
    }

    private ResultActions deleteJson(String uri, String token) throws Exception {
        return perform(delete(uri), token);
    }

    private ResultActions perform(MockHttpServletRequestBuilder request, String token) throws Exception {
        request.accept(MediaType.APPLICATION_JSON);
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        return mockMvc.perform(request);
    }

    private org.springframework.test.web.servlet.ResultMatcher successContract() {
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

    private org.springframework.test.web.servlet.ResultMatcher exactUnifiedError(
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
                    || !root.path("data").isNull()
                    || !root.has("traceId")
                    || !root.path("traceId").isNull()) {
                throw new AssertionError("Unexpected unified error body: " + root);
            }
            assertThat(result.getResponse().getContentType()).isNotNull();
            assertThat(result.getResponse().getContentType()).contains("application/json");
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

    private static JsonNode findNode(JsonNode nodes, String id) {
        JsonNode direct = findChildByField(nodes, "id", id);
        if (!direct.isMissingNode()) {
            return direct;
        }
        for (JsonNode node : nodes) {
            JsonNode descendant = findNode(node.path("children"), id);
            if (!descendant.isMissingNode()) {
                return descendant;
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

    private static List<String> childIds(JsonNode nodes) {
        List<String> ids = new ArrayList<>();
        nodes.forEach(node -> ids.add(node.path("id").asText()));
        return ids;
    }

    private Set<Long> queryRoleMenuIds(Long roleId) {
        return new LinkedHashSet<>(jdbcTemplate.queryForList(
                "SELECT menu_id FROM sys_role_menu WHERE role_id = ?",
                Long.class,
                roleId
        ));
    }

    private String passwordHash(String userId) {
        return jdbcTemplate.queryForObject(
                "SELECT password_hash FROM sys_user WHERE id = ?",
                String.class,
                Long.valueOf(userId)
        );
    }

    private void createRoleMenuInsertFailureConstraint(Long roleId) {
        jdbcTemplate.execute("""
                ALTER TABLE sys_role_menu
                ADD CONSTRAINT system_management_role_menu_failure
                CHECK (role_id <> %d OR menu_id <> 3)
                """.formatted(roleId));
    }

    private void dropRoleMenuInsertFailureConstraint() {
        jdbcTemplate.execute("""
                ALTER TABLE sys_role_menu
                DROP CHECK system_management_role_menu_failure
                """);
    }

    private static String uniqueUsername(String prefix) {
        String suffix = UUID.randomUUID().toString().replace("-", "");
        return prefix + "-" + suffix;
    }

    private static String syntheticPassword(String prefix) {
        return prefix + "-" + UUID.randomUUID() + "-synthetic";
    }
}
