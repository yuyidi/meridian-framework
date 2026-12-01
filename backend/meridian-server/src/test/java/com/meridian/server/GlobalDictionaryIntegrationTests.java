package com.meridian.server;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.StreamSupport;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.flyway.enabled=true",
        "spring.flyway.community-db-support-enabled=true",
        "meridian.security.initial-admin.enabled=true",
        "meridian.security.initial-admin.username=global-dictionary-admin",
        "meridian.security.initial-admin.password=global-dictionary-admin-password-123"
})
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@Testcontainers
class GlobalDictionaryIntegrationTests {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Set<String> UNIFIED_RESPONSE_FIELDS = Set.of(
            "code", "message", "data", "traceId"
    );
    private static final long ORDINARY_USER_ID = 92_000L;
    private static final long ORDINARY_USER_ROLE_ID = 92_100L;
    private static final long SYSTEM_ADMIN_USER_ID = 92_010L;
    private static final long SYSTEM_ADMIN_USER_ROLE_ID = 92_110L;
    private static final String ADMIN_USERNAME = "global-dictionary-admin";
    private static final String ADMIN_PASSWORD = "global-dictionary-admin-password-123";

    @Container
    static MySQLContainer<?> mysql = new MySQLContainer<>("mysql:8.0")
            .withDatabaseName("meridian_global_dictionary")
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
    private String systemAdminUsername;
    private String systemAdminPassword;

    @BeforeEach
    void insertOrdinaryUserWithoutDictionaryPermissions() {
        ordinaryUsername = "dict-user-" + UUID.randomUUID();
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
                "Global Dictionary User",
                ordinaryUsername + "@example.com",
                "13800009200"
        );
        jdbcTemplate.update(
                """
                INSERT INTO sys_user_role(id, user_id, role_id)
                VALUES (?, ?, 2)
                """,
                ORDINARY_USER_ROLE_ID,
                ORDINARY_USER_ID
        );

        systemAdminUsername = "dict-system-admin-" + UUID.randomUUID();
        systemAdminPassword = UUID.randomUUID() + "-synthetic";
        jdbcTemplate.update(
                """
                INSERT INTO sys_user(
                    id, username, password_hash, nickname, email, phone, org_id, status, deleted
                )
                VALUES (?, ?, ?, ?, ?, ?, 1, 1, 0)
                """,
                SYSTEM_ADMIN_USER_ID,
                systemAdminUsername,
                passwordEncoder.encode(systemAdminPassword),
                "Global Dictionary System Admin",
                systemAdminUsername + "@example.com",
                "13800009210"
        );
        jdbcTemplate.update(
                """
                INSERT INTO sys_user_role(id, user_id, role_id)
                VALUES (?, ?, 3)
                """,
                SYSTEM_ADMIN_USER_ROLE_ID,
                SYSTEM_ADMIN_USER_ID
        );
    }

    @AfterEach
    void removeDictionaryAccessUsers() {
        jdbcTemplate.update(
                "DELETE FROM sys_refresh_token WHERE user_id IN (?, ?)",
                ORDINARY_USER_ID,
                SYSTEM_ADMIN_USER_ID
        );
        jdbcTemplate.update(
                "DELETE FROM sys_user_role WHERE user_id IN (?, ?)",
                ORDINARY_USER_ID,
                SYSTEM_ADMIN_USER_ID
        );
        jdbcTemplate.update(
                "DELETE FROM sys_user WHERE id IN (?, ?)",
                ORDINARY_USER_ID,
                SYSTEM_ADMIN_USER_ID
        );
    }

    @Test
    void globalDictionaryApisCoverAuthorizationCrudDuplicatesSortingAndLogicalDeletion() throws Exception {
        String adminToken = login(ADMIN_USERNAME, ADMIN_PASSWORD);
        String systemAdminToken = login(systemAdminUsername, systemAdminPassword);
        String ordinaryToken = login(ordinaryUsername, ordinaryPassword);

        MvcResult permissionsResult = getOk("/api/me/permissions", systemAdminToken)
                .andReturn();
        List<String> systemAdminPermissions = StreamSupport.stream(
                        data(permissionsResult).spliterator(), false)
                .map(JsonNode::asText)
                .sorted()
                .toList();
        assertThat(systemAdminPermissions)
                .contains(
                        "system:dict-item:create",
                        "system:dict-item:delete",
                        "system:dict-item:list",
                        "system:dict-item:update",
                        "system:dict:create",
                        "system:dict:delete",
                        "system:dict:list",
                        "system:dict:update"
                );

        MvcResult menusResult = getOk("/api/me/menus", systemAdminToken).andReturn();
        assertThat(data(menusResult).findValuesAsText("routePath"))
                .contains("/system/dicts");

        unauthorizedDictionaryApisReturn403(ordinaryToken);

        getOk("/api/system/dicts", adminToken)
                .andExpect(jsonPath("$.data.records").isEmpty())
                .andExpect(jsonPath("$.data.total").value(0))
                .andExpect(jsonPath("$.data.page").value(1))
                .andExpect(jsonPath("$.data.size").value(20));

        MvcResult typeCreateResult = postOk(
                        "/api/system/dicts",
                        systemAdminToken,
                        """
                        {"code":"user-status","name":"User status","status":1,"remark":"User status options"}
                        """
                )
                .andExpect(jsonPath("$.data.id").isNotEmpty())
                .andExpect(jsonPath("$.data.code").value("user-status"))
                .andExpect(jsonPath("$.data.name").value("User status"))
                .andExpect(jsonPath("$.data.status").value(1))
                .andExpect(jsonPath("$.data.remark").value("User status options"))
                .andExpect(jsonPath("$.data.itemCount").value(0))
                .andExpect(jsonPath("$.data.createdAt").isNotEmpty())
                .andReturn();
        String typeId = data(typeCreateResult).path("id").asText();

        postJson(
                        "/api/system/dicts",
                        adminToken,
                        """
                        {"code":"user-status","name":"Duplicate user status","status":1}
                        """
                )
                .andExpect(status().isBadRequest())
                .andExpect(exactUnifiedError(
                        "COMMON_0002",
                        "Dictionary code already exists: user-status"
                ));

        putOk(
                        "/api/system/dicts/" + typeId,
                        adminToken,
                        """
                        {"code":"account-status","name":"Account status","status":1,"remark":"Account status options"}
                        """
                )
                .andExpect(jsonPath("$.data.id").value(typeId))
                .andExpect(jsonPath("$.data.code").value("account-status"))
                .andExpect(jsonPath("$.data.name").value("Account status"))
                .andExpect(jsonPath("$.data.status").value(1))
                .andExpect(jsonPath("$.data.remark").value("Account status options"))
                .andExpect(jsonPath("$.data.itemCount").value(0));

        String pendingItemId = createItem(
                adminToken,
                typeId,
                "Pending",
                "PENDING",
                3,
                1,
                "Pending account"
        );
        String activeItemId = createItem(
                adminToken,
                typeId,
                "Active",
                "ACTIVE",
                1,
                1,
                "Active account"
        );
        String disabledItemId = createItem(
                adminToken,
                typeId,
                "Disabled",
                "DISABLED",
                2,
                0,
                "Disabled account"
        );

        postJson(
                        "/api/system/dicts/" + typeId + "/items",
                        adminToken,
                        """
                        {"label":"Duplicate pending","value":"PENDING","sort":4,"status":1}
                        """
                )
                .andExpect(status().isBadRequest())
                .andExpect(exactUnifiedError(
                        "COMMON_0002",
                        "Dictionary item value already exists: PENDING"
                ));

        MvcResult itemPageResult = getOk(
                        "/api/system/dicts/" + typeId + "/items?page=1&size=20",
                        adminToken
                )
                .andExpect(jsonPath("$.data.records.length()").value(3))
                .andReturn();
        JsonNode items = data(itemPageResult).path("records");
        assertThat(fieldValues(items, "id"))
                .containsExactly(activeItemId, disabledItemId, pendingItemId);
        assertThat(fieldValues(items, "label"))
                .containsExactly("Active", "Disabled", "Pending");
        assertThat(fieldValues(items, "value"))
                .containsExactly("ACTIVE", "DISABLED", "PENDING");
        assertThat(fieldValues(items, "sort"))
                .containsExactly("1", "2", "3");

        MvcResult optionsResult = getOk(
                        "/api/system/dicts/by-code/account-status/items",
                        adminToken
                )
                .andExpect(jsonPath("$.data.length()").value(2))
                .andReturn();
        JsonNode options = data(optionsResult);
        assertThat(fieldValues(options, "label")).containsExactly("Active", "Pending");
        assertThat(fieldValues(options, "value")).containsExactly("ACTIVE", "PENDING");
        assertThat(fieldValues(options, "sort")).containsExactly("1", "3");
        assertThat(fieldValues(options, "id"))
                .containsExactly(activeItemId, pendingItemId)
                .doesNotContain(disabledItemId);

        deleteOk("/api/system/dicts/" + typeId, adminToken)
                .andExpect(jsonPath("$.data").doesNotExist());

        assertThat(jdbcTemplate.queryForObject(
                "SELECT deleted FROM sys_dict_type WHERE id = ?",
                Integer.class,
                Long.valueOf(typeId)
        )).isOne();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT delete_token FROM sys_dict_type WHERE id = ?",
                Long.class,
                Long.valueOf(typeId)
        )).isEqualTo(Long.valueOf(typeId));

        for (String itemId : List.of(pendingItemId, activeItemId, disabledItemId)) {
            assertThat(jdbcTemplate.queryForObject(
                    "SELECT deleted FROM sys_dict_item WHERE id = ?",
                    Integer.class,
                    Long.valueOf(itemId)
            )).isOne();
            assertThat(jdbcTemplate.queryForObject(
                    "SELECT delete_token FROM sys_dict_item WHERE id = ?",
                    Long.class,
                    Long.valueOf(itemId)
            )).isEqualTo(Long.valueOf(itemId));
        }

        MvcResult reusedTypeResult = postOk(
                        "/api/system/dicts",
                        adminToken,
                        """
                        {"code":"account-status","name":"Reused account status","status":1}
                        """
                )
                .andExpect(jsonPath("$.data.id").isNotEmpty())
                .andExpect(jsonPath("$.data.code").value("account-status"))
                .andReturn();
        String reusedTypeId = data(reusedTypeResult).path("id").asText();

        String reusedItemId = createItem(
                adminToken,
                reusedTypeId,
                "Reused active",
                "ACTIVE",
                1,
                1,
                "Reused after type deletion"
        );
        deleteOk("/api/system/dicts/" + reusedTypeId + "/items/" + reusedItemId, adminToken);
        String recreatedItemId = createItem(
                adminToken,
                reusedTypeId,
                "Recreated active",
                "ACTIVE",
                1,
                1,
                "Reused after item deletion"
        );
        assertThat(recreatedItemId).isNotEqualTo(reusedItemId);
    }

    @Test
    void dictionaryParentDeletionIsSerializedWithChildCreateAndUpdate() throws Exception {
        String adminToken = login(ADMIN_USERNAME, ADMIN_PASSWORD);

        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            CyclicBarrier createBarrier = new CyclicBarrier(2);
            MvcResult createTypeResult = postOk(
                            "/api/system/dicts",
                            adminToken,
                            """
                            {"code":"race-create","name":"Race create","status":1}
                            """
                    )
                    .andReturn();
            String createTypeId = data(createTypeResult).path("id").asText();

            Future<Integer> deletionStatus = executor.submit(() -> {
                createBarrier.await();
                return deleteJson("/api/system/dicts/" + createTypeId, adminToken)
                        .andReturn()
                        .getResponse()
                        .getStatus();
            });
            Future<Integer> createStatus = executor.submit(() -> {
                createBarrier.await();
                return postJson(
                                "/api/system/dicts/" + createTypeId + "/items",
                                adminToken,
                                """
                                {"label":"Race value","value":"RACE","sort":1,"status":1}
                                """
                        )
                        .andReturn()
                        .getResponse()
                        .getStatus();
            });

            assertThat(deletionStatus.get(10, TimeUnit.SECONDS)).isEqualTo(200);
            assertThat(createStatus.get(10, TimeUnit.SECONDS)).isIn(200, 404);
            assertThat(jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM sys_dict_item WHERE type_id = ? AND deleted = 0",
                    Integer.class,
                    Long.valueOf(createTypeId)
            )).isZero();

            CyclicBarrier updateBarrier = new CyclicBarrier(2);
            MvcResult updateTypeResult = postOk(
                            "/api/system/dicts",
                            adminToken,
                            """
                            {"code":"race-update","name":"Race update","status":1}
                            """
                    )
                    .andReturn();
            String updateTypeId = data(updateTypeResult).path("id").asText();
            String updateItemId = createItem(
                    adminToken,
                    updateTypeId,
                    "Race item",
                    "RACE",
                    1,
                    1,
                    "Race update item"
            );

            Future<Integer> updateDeletionStatus = executor.submit(() -> {
                updateBarrier.await();
                return deleteJson("/api/system/dicts/" + updateTypeId, adminToken)
                        .andReturn()
                        .getResponse()
                        .getStatus();
            });
            Future<Integer> updateStatus = executor.submit(() -> {
                updateBarrier.await();
                return putJson(
                                "/api/system/dicts/" + updateTypeId + "/items/" + updateItemId,
                                adminToken,
                                """
                                {"label":"Updated race item","value":"UPDATED","sort":2,"status":1}
                                """
                        )
                        .andReturn()
                        .getResponse()
                        .getStatus();
            });

            assertThat(updateDeletionStatus.get(10, TimeUnit.SECONDS)).isEqualTo(200);
            assertThat(updateStatus.get(10, TimeUnit.SECONDS)).isIn(200, 404);
            assertThat(jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM sys_dict_item WHERE type_id = ? AND deleted = 0",
                    Integer.class,
                    Long.valueOf(updateTypeId)
            )).isZero();
        } finally {
            executor.shutdownNow();
            assertThat(executor.awaitTermination(10, TimeUnit.SECONDS)).isTrue();
        }
    }

    private void unauthorizedDictionaryApisReturn403(String ordinaryToken) throws Exception {
        getJson("/api/system/dicts", ordinaryToken)
                .andExpect(status().isForbidden())
                .andExpect(exactUnifiedError("AUTH_1003", "Permission denied"));
        getJson("/api/system/dicts/by-code/account-status/items", ordinaryToken)
                .andExpect(status().isForbidden())
                .andExpect(exactUnifiedError("AUTH_1003", "Permission denied"));
        postJson(
                        "/api/system/dicts",
                        ordinaryToken,
                        """
                        {"code":"unauthorized","name":"Unauthorized","status":1}
                        """
                )
                .andExpect(status().isForbidden())
                .andExpect(exactUnifiedError("AUTH_1003", "Permission denied"));
        putJson(
                        "/api/system/dicts/1",
                        ordinaryToken,
                        """
                        {"code":"unauthorized-update","name":"Unauthorized","status":1}
                        """
                )
                .andExpect(status().isForbidden())
                .andExpect(exactUnifiedError("AUTH_1003", "Permission denied"));
        deleteJson("/api/system/dicts/1", ordinaryToken)
                .andExpect(status().isForbidden())
                .andExpect(exactUnifiedError("AUTH_1003", "Permission denied"));
        getJson("/api/system/dicts/1/items", ordinaryToken)
                .andExpect(status().isForbidden())
                .andExpect(exactUnifiedError("AUTH_1003", "Permission denied"));
        postJson(
                        "/api/system/dicts/1/items",
                        ordinaryToken,
                        """
                        {"label":"Unauthorized","value":"UNAUTHORIZED","sort":1,"status":1}
                        """
                )
                .andExpect(status().isForbidden())
                .andExpect(exactUnifiedError("AUTH_1003", "Permission denied"));
        putJson(
                        "/api/system/dicts/1/items/1",
                        ordinaryToken,
                        """
                        {"label":"Unauthorized","value":"UNAUTHORIZED","sort":1,"status":1}
                        """
                )
                .andExpect(status().isForbidden())
                .andExpect(exactUnifiedError("AUTH_1003", "Permission denied"));
        deleteJson("/api/system/dicts/1/items/1", ordinaryToken)
                .andExpect(status().isForbidden())
                .andExpect(exactUnifiedError("AUTH_1003", "Permission denied"));
    }

    private String createItem(
            String adminToken,
            String typeId,
            String label,
            String value,
            int sort,
            int status,
            String remark
    ) throws Exception {
        MvcResult result = postOk(
                        "/api/system/dicts/" + typeId + "/items",
                        adminToken,
                        """
                        {"label":"%s","value":"%s","sort":%d,"status":%d,"remark":"%s"}
                        """.formatted(label, value, sort, status, remark)
                )
                .andExpect(jsonPath("$.data.id").isNotEmpty())
                .andExpect(jsonPath("$.data.typeId").value(typeId))
                .andExpect(jsonPath("$.data.label").value(label))
                .andExpect(jsonPath("$.data.value").value(value))
                .andExpect(jsonPath("$.data.sort").value(sort))
                .andExpect(jsonPath("$.data.status").value(status))
                .andExpect(jsonPath("$.data.remark").value(remark))
                .andReturn();
        return data(result).path("id").asText();
    }

    private String login(String username, String password) throws Exception {
        MvcResult result = postJson("/api/auth/login", null, """
                        {"username":"%s","password":"%s"}
                        """.formatted(username, password))
                .andExpect(status().isOk())
                .andExpect(successContract())
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty())
                .andReturn();
        return data(result).path("accessToken").asText();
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

    private ResultActions deleteJson(String uri, String token) throws Exception {
        return perform(delete(uri), token);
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

    private static List<String> fieldValues(JsonNode nodes, String fieldName) {
        return StreamSupport.stream(nodes.spliterator(), false)
                .map(node -> node.path(fieldName).asText())
                .toList();
    }
}
