package com.meridian.server;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.StreamSupport;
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
    }

    @Test
    void globalDictionaryApisCoverAuthorizationCrudDuplicatesSortingAndLogicalDeletion() throws Exception {
        String adminToken = login(ADMIN_USERNAME, ADMIN_PASSWORD);
        String ordinaryToken = login(ordinaryUsername, ordinaryPassword);

        unauthorizedDictionaryApisReturn403(ordinaryToken);

        getOk("/api/system/dicts", adminToken)
                .andExpect(jsonPath("$.data.records").isEmpty())
                .andExpect(jsonPath("$.data.total").value(0))
                .andExpect(jsonPath("$.data.page").value(1))
                .andExpect(jsonPath("$.data.size").value(20));

        MvcResult typeCreateResult = postOk(
                        "/api/system/dicts",
                        adminToken,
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
