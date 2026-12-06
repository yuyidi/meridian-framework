package com.meridian.server;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.flyway.enabled=true",
        "spring.flyway.community-db-support-enabled=true",
        "meridian.security.initial-admin.enabled=true",
        "meridian.security.initial-admin.username=data-permissions-admin",
        "meridian.security.initial-admin.password=data-permissions-admin-synthetic-password-123"
})
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@Testcontainers
class DataPermissionsIntegrationTests {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Set<String> UNIFIED_RESPONSE_FIELDS = Set.of(
            "code", "message", "data", "traceId"
    );
    private static final String ADMIN_USERNAME = "data-permissions-admin";
    private static final String ADMIN_PASSWORD = "data-permissions-admin-synthetic-password-123";
    private static final long ROOT_ORG_ID = 91_000L;
    private static final long CHILD_ORG_ID = 91_001L;
    private static final long OUTSIDE_ORG_ID = 91_002L;
    private static final long DISABLED_OUTSIDE_ORG_ID = 91_003L;

    @Container
    static MySQLContainer<?> mysql = new MySQLContainer<>("mysql:8.0")
            .withDatabaseName("meridian_data_permissions")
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
    void dataPermissionsCoverMigrationScopingMutationsLogsRolesAndResultContract() throws Exception {
        // Scenario 1: Flyway V7 creates the column and seeds the built-in role values.
        Map<String, Object> column = jdbcTemplate.queryForMap("""
                SELECT DATA_TYPE, COLUMN_DEFAULT, IS_NULLABLE
                FROM information_schema.COLUMNS
                WHERE TABLE_SCHEMA = DATABASE()
                  AND TABLE_NAME = 'sys_role'
                  AND COLUMN_NAME = 'data_scope'
                """);
        assertThat(column)
                .containsEntry("DATA_TYPE", "tinyint")
                .containsEntry("COLUMN_DEFAULT", "4")
                .containsEntry("IS_NULLABLE", "NO");
        Map<String, Integer> seededScopes = jdbcTemplate.query(
                """
                SELECT code, data_scope
                FROM sys_role
                WHERE code IN ('SUPER_ADMIN', 'SYSTEM_ADMIN', 'USER')
                  AND deleted = 0
                """,
                (resultSet, rowNum) -> Map.entry(
                        resultSet.getString("code"),
                        resultSet.getInt("data_scope")
                )
        ).stream().collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
        assertThat(seededScopes)
                .containsEntry("SUPER_ADMIN", 1)
                .containsEntry("SYSTEM_ADMIN", 1)
                .containsEntry("USER", 4);

        LoginSession admin = login(ADMIN_USERNAME, ADMIN_PASSWORD);

        insertOrganization(ROOT_ORG_ID, null, "Data Permissions Root", "/root/", 900);
        insertOrganization(
                CHILD_ORG_ID,
                ROOT_ORG_ID,
                "Data Permissions Child",
                "/root/child/",
                901
        );
        insertOrganization(
                OUTSIDE_ORG_ID,
                null,
                "Data Permissions Outside",
                "/outside/",
                902
        );
        insertOrganization(
                DISABLED_OUTSIDE_ORG_ID,
                null,
                "Data Permissions Disabled Outside",
                "/disabled-outside/",
                903
        );
        jdbcTemplate.update(
                "UPDATE sys_org SET status = 0 WHERE id = ?",
                DISABLED_OUTSIDE_ORG_ID
        );

        String allRoleId = createRole(admin.accessToken(), "DP_IT_ALL", "ALL");
        String orgChildrenRoleId = createRole(
                admin.accessToken(),
                "DP_IT_ORG_AND_CHILDREN",
                "ORG_AND_CHILDREN"
        );
        String orgOnlyRoleId = createRole(admin.accessToken(), "DP_IT_ORG_ONLY", "ORG_ONLY");
        String selfRoleId = createRole(admin.accessToken(), "DP_IT_SELF", "SELF");
        grantAllMenus(admin.accessToken(), allRoleId);
        grantAllMenus(admin.accessToken(), orgChildrenRoleId);
        grantAllMenus(admin.accessToken(), orgOnlyRoleId);
        grantAllMenus(admin.accessToken(), selfRoleId);

        // Scenario 11: the supported role update API persists a dataScope change.
        String updatableRoleId = createRole(admin.accessToken(), "DP_IT_ROLE_UPDATE", "SELF");
        putOk(
                        "/api/system/roles/" + updatableRoleId,
                        admin.accessToken(),
                        """
                        {"name":"Data Permissions Updated Role","description":"Updated by integration test","status":1,"dataScope":"ORG_ONLY"}
                        """
                )
                .andExpect(jsonPath("$.data.id").value(updatableRoleId))
                .andExpect(jsonPath("$.data.code").value("DP_IT_ROLE_UPDATE"))
                .andExpect(jsonPath("$.data.dataScope").value("ORG_ONLY"));
        assertThat(jdbcTemplate.queryForObject(
                "SELECT data_scope FROM sys_role WHERE id = ?",
                Integer.class,
                Long.valueOf(updatableRoleId)
        )).isEqualTo(3);

        UserFixture allUser = createUser(
                admin.accessToken(),
                "dp-it-all-" + UUID.randomUUID(),
                ROOT_ORG_ID,
                allRoleId
        );
        UserFixture orgChildrenUser = createUser(
                admin.accessToken(),
                "dp-it-org-children-" + UUID.randomUUID(),
                ROOT_ORG_ID,
                orgChildrenRoleId
        );
        UserFixture childUser = createUser(
                admin.accessToken(),
                "dp-it-child-" + UUID.randomUUID(),
                CHILD_ORG_ID,
                orgChildrenRoleId
        );
        UserFixture orgOnlyUser = createUser(
                admin.accessToken(),
                "dp-it-org-only-" + UUID.randomUUID(),
                ROOT_ORG_ID,
                orgOnlyRoleId
        );
        UserFixture selfUser = createUser(
                admin.accessToken(),
                "dp-it-self-" + UUID.randomUUID(),
                ROOT_ORG_ID,
                selfRoleId
        );
        UserFixture outsideUser = createUser(
                admin.accessToken(),
                "dp-it-outside-" + UUID.randomUUID(),
                OUTSIDE_ORG_ID,
                orgOnlyRoleId
        );

        LoginSession allToken = login(allUser.username(), allUser.password());
        LoginSession orgChildrenToken = login(orgChildrenUser.username(), orgChildrenUser.password());
        LoginSession childToken = login(childUser.username(), childUser.password());
        LoginSession orgOnlyToken = login(orgOnlyUser.username(), orgOnlyUser.password());
        LoginSession selfToken = login(selfUser.username(), selfUser.password());
        LoginSession outsideToken = login(outsideUser.username(), outsideUser.password());

        String unknownUsername = "dp-it-unknown-" + UUID.randomUUID();
        postJson("/api/auth/login", null, """
                        {"username":"%s","password":"not-the-password"}
                        """.formatted(unknownUsername))
                .andExpect(status().isBadRequest())
                .andExpect(exactUnifiedError("AUTH_1001", "Invalid username or password"));

        // Each actor performs an in-scope user update, creating one operation log per organization.
        updateOwnNickname(allToken, allUser, "All Scope Updated");
        updateOwnNickname(orgChildrenToken, orgChildrenUser, "Org Children Updated");
        updateOwnNickname(childToken, childUser, "Child Updated");
        updateOwnNickname(orgOnlyToken, orgOnlyUser, "Org Only Updated");
        updateOwnNickname(selfToken, selfUser, "Self Updated");
        updateOwnNickname(outsideToken, outsideUser, "Outside Updated");

        // Scenario 2: ALL sees users, organizations, and logs across all three organizations.
        MvcResult allUsersResult = getOk("/api/system/users?keyword=dp-it-&page=1&size=100", allToken.accessToken())
                .andReturn();
        assertThat(usernames(data(allUsersResult).path("records")))
                .containsExactlyInAnyOrder(
                        allUser.username(),
                        orgChildrenUser.username(),
                        childUser.username(),
                        orgOnlyUser.username(),
                        selfUser.username(),
                        outsideUser.username()
                );
        assertThat(data(allUsersResult).path("total").asLong()).isEqualTo(6);

        MvcResult allOrgsResult = getOk("/api/system/orgs", allToken.accessToken()).andReturn();
        assertThat(organizationPaths(data(allOrgsResult)))
                .contains("/root/", "/root/child/", "/outside/");

        MvcResult allLoginLogsResult = getOk(
                        "/api/system/login-logs?keyword=dp-it-&page=1&size=100",
                        allToken.accessToken()
                )
                .andReturn();
        assertThat(loginLogUsernames(data(allLoginLogsResult).path("records")))
                .containsExactlyInAnyOrder(
                        allUser.username(),
                        orgChildrenUser.username(),
                        childUser.username(),
                        orgOnlyUser.username(),
                        selfUser.username(),
                        outsideUser.username(),
                        unknownUsername
                );
        assertThat(data(allLoginLogsResult).path("total").asLong()).isEqualTo(7);

        MvcResult allOperationLogsResult = getOk(
                        operationLogsUri(),
                        allToken.accessToken()
                )
                .andReturn();
        assertThat(operationLogUsernames(data(allOperationLogsResult).path("records")))
                .containsExactlyInAnyOrder(
                        allUser.username(),
                        orgChildrenUser.username(),
                        childUser.username(),
                        orgOnlyUser.username(),
                        selfUser.username(),
                        outsideUser.username()
                );
        assertThat(data(allOperationLogsResult).path("total").asLong()).isEqualTo(6);

        // Scenario 3: ORG_AND_CHILDREN sees root and child users, organizations, and logs.
        MvcResult orgChildrenUsersResult = getOk(
                        "/api/system/users?keyword=dp-it-&page=1&size=100",
                        orgChildrenToken.accessToken()
                )
                .andReturn();
        assertThat(usernames(data(orgChildrenUsersResult).path("records")))
                .containsExactlyInAnyOrder(
                        allUser.username(),
                        orgChildrenUser.username(),
                        childUser.username(),
                        orgOnlyUser.username(),
                        selfUser.username()
                );
        assertThat(data(orgChildrenUsersResult).path("total").asLong()).isEqualTo(5);

        MvcResult orgChildrenOrgsResult = getOk("/api/system/orgs", orgChildrenToken.accessToken())
                .andReturn();
        assertThat(organizationPaths(data(orgChildrenOrgsResult)))
                .containsExactlyInAnyOrder("/root/", "/root/child/");

        MvcResult orgChildrenLoginLogsResult = getOk(
                        "/api/system/login-logs?keyword=dp-it-&page=1&size=100",
                        orgChildrenToken.accessToken()
                )
                .andReturn();
        assertThat(loginLogUsernames(data(orgChildrenLoginLogsResult).path("records")))
                .containsExactlyInAnyOrder(
                        allUser.username(),
                        orgChildrenUser.username(),
                        childUser.username(),
                        orgOnlyUser.username(),
                        selfUser.username()
                );
        assertThat(data(orgChildrenLoginLogsResult).path("total").asLong()).isEqualTo(5);

        MvcResult orgChildrenOperationLogsResult = getOk(
                        operationLogsUri(),
                        orgChildrenToken.accessToken()
                )
                .andReturn();
        assertThat(operationLogUsernames(data(orgChildrenOperationLogsResult).path("records")))
                .containsExactlyInAnyOrder(
                        allUser.username(),
                        orgChildrenUser.username(),
                        childUser.username(),
                        orgOnlyUser.username(),
                        selfUser.username()
                );
        assertThat(data(orgChildrenOperationLogsResult).path("total").asLong()).isEqualTo(5);

        // Scenario 4: ORG_ONLY sees only users, organizations, and logs in its own organization.
        MvcResult orgOnlyUsersResult = getOk(
                        "/api/system/users?keyword=dp-it-&page=1&size=100",
                        orgOnlyToken.accessToken()
                )
                .andReturn();
        assertThat(usernames(data(orgOnlyUsersResult).path("records")))
                .containsExactlyInAnyOrder(
                        allUser.username(),
                        orgChildrenUser.username(),
                        orgOnlyUser.username(),
                        selfUser.username()
                );
        assertThat(data(orgOnlyUsersResult).path("total").asLong()).isEqualTo(4);

        MvcResult orgOnlyOrgsResult = getOk("/api/system/orgs", orgOnlyToken.accessToken()).andReturn();
        assertThat(organizationPaths(data(orgOnlyOrgsResult)))
                .containsExactly("/root/");

        MvcResult orgOnlyLoginLogsResult = getOk(
                        "/api/system/login-logs?keyword=dp-it-&page=1&size=100",
                        orgOnlyToken.accessToken()
                )
                .andReturn();
        assertThat(loginLogUsernames(data(orgOnlyLoginLogsResult).path("records")))
                .containsExactlyInAnyOrder(
                        allUser.username(),
                        orgChildrenUser.username(),
                        orgOnlyUser.username(),
                        selfUser.username()
                );
        assertThat(data(orgOnlyLoginLogsResult).path("total").asLong()).isEqualTo(4);

        MvcResult orgOnlyOperationLogsResult = getOk(
                        operationLogsUri(),
                        orgOnlyToken.accessToken()
                )
                .andReturn();
        assertThat(operationLogUsernames(data(orgOnlyOperationLogsResult).path("records")))
                .containsExactlyInAnyOrder(
                        allUser.username(),
                        orgChildrenUser.username(),
                        orgOnlyUser.username(),
                        selfUser.username()
                );
        assertThat(data(orgOnlyOperationLogsResult).path("total").asLong()).isEqualTo(4);

        // Scenario 5: SELF sees only its own user and own logs.
        MvcResult selfUsersResult = getOk(
                        "/api/system/users?keyword=dp-it-&page=1&size=100",
                        selfToken.accessToken()
                )
                .andReturn();
        assertThat(usernames(data(selfUsersResult).path("records")))
                .containsExactly(selfUser.username());
        assertThat(data(selfUsersResult).path("total").asLong()).isEqualTo(1);

        MvcResult selfOrgsResult = getOk("/api/system/orgs", selfToken.accessToken()).andReturn();
        assertThat(organizationPaths(data(selfOrgsResult))).containsExactly("/root/");

        MvcResult selfLoginLogsResult = getOk(
                        "/api/system/login-logs?keyword=dp-it-&page=1&size=100",
                        selfToken.accessToken()
                )
                .andReturn();
        assertThat(loginLogUsernames(data(selfLoginLogsResult).path("records")))
                .containsExactly(selfUser.username());
        assertThat(data(selfLoginLogsResult).path("total").asLong()).isEqualTo(1);

        MvcResult selfOperationLogsResult = getOk(
                        operationLogsUri(),
                        selfToken.accessToken()
                )
                .andReturn();
        assertThat(operationLogUsernames(data(selfOperationLogsResult).path("records")))
                .containsExactly(selfUser.username());
        assertThat(data(selfOperationLogsResult).path("total").asLong()).isEqualTo(1);

        // Scenario 6: an out-of-scope user detail is indistinguishable from a missing row.
        getJson("/api/system/users/" + outsideUser.userId(), orgChildrenToken.accessToken())
                .andExpect(status().isNotFound())
                .andExpect(exactUnifiedError("COMMON_0404", "Data not found"));

        // Scenario 7: an out-of-scope user update returns the same 404 contract and does not mutate.
        putJson(
                        "/api/system/users/" + outsideUser.userId(),
                        orgChildrenToken.accessToken(),
                        """
                        {"nickname":"Out Of Scope User","email":null,"phone":null,"orgId":"%s","roleIds":["%s"],"remark":"Must not be written"}
                        """.formatted(OUTSIDE_ORG_ID, orgOnlyRoleId)
                )
                .andExpect(status().isNotFound())
                .andExpect(exactUnifiedError("COMMON_0404", "Data not found"));
        assertThat(jdbcTemplate.queryForObject(
                "SELECT nickname FROM sys_user WHERE id = ?",
                String.class,
                Long.valueOf(outsideUser.userId())
        )).isEqualTo("Outside Updated");

        // Scenario 7b: an in-scope target cannot be moved to a disabled out-of-scope organization.
        putJson(
                        "/api/system/users/" + allUser.userId(),
                        orgChildrenToken.accessToken(),
                        """
                        {"nickname":"Out Of Scope Destination","email":null,"phone":null,"orgId":"%s","roleIds":["%s"],"remark":"Must not be written"}
                        """.formatted(DISABLED_OUTSIDE_ORG_ID, selfRoleId)
                )
                .andExpect(status().isNotFound())
                .andExpect(exactUnifiedError("COMMON_0404", "Data not found"));
        assertThat(jdbcTemplate.queryForMap(
                        "SELECT nickname, email, phone, org_id, remark FROM sys_user WHERE id = ?",
                        Long.valueOf(allUser.userId())
                ))
                .containsEntry("nickname", "All Scope Updated")
                .containsEntry("email", allUser.username() + "@example.com")
                .containsEntry("phone", "13812345678")
                .containsEntry("org_id", ROOT_ORG_ID)
                .containsEntry("remark", "Updated for operation log fixture");
        assertThat(jdbcTemplate.queryForList(
                        "SELECT role_id FROM sys_user_role WHERE user_id = ? ORDER BY id",
                        Long.class,
                        Long.valueOf(allUser.userId())
                )).containsExactly(Long.parseLong(allRoleId));

        // Scenario 8: an out-of-scope organization update returns COMMON_0404 and does not mutate.
        putJson(
                        "/api/system/orgs/" + OUTSIDE_ORG_ID,
                        orgChildrenToken.accessToken(),
                        """
                        {"name":"Out Of Scope Organization","parentId":null,"sort":999,"status":1,"remark":"Must not be written"}
                        """
                )
                .andExpect(status().isNotFound())
                .andExpect(exactUnifiedError("COMMON_0404", "Data not found"));
        assertThat(jdbcTemplate.queryForObject(
                "SELECT name FROM sys_org WHERE id = ?",
                String.class,
                OUTSIDE_ORG_ID
        )).isEqualTo("Data Permissions Outside");

        // Scenario 9: creating below an out-of-scope parent returns COMMON_0404.
        postJson(
                        "/api/system/orgs",
                        orgChildrenToken.accessToken(),
                        """
                        {"name":"Denied Data Permissions Child","parentId":"%s","sort":999,"status":1,"remark":"Must not be created"}
                        """.formatted(OUTSIDE_ORG_ID)
                )
                .andExpect(status().isNotFound())
                .andExpect(exactUnifiedError("COMMON_0404", "Data not found"));
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sys_org WHERE name = 'Denied Data Permissions Child'",
                Long.class
        )).isZero();

        // Scenario 9b: only ALL may create a root organization.
        UserFixture rootlessSelfUser = createUser(
                admin.accessToken(),
                "rootless-self-" + UUID.randomUUID(),
                ROOT_ORG_ID,
                selfRoleId
        );
        jdbcTemplate.update(
                "UPDATE sys_user SET org_id = NULL WHERE id = ?",
                Long.valueOf(rootlessSelfUser.userId())
        );
        LoginSession rootlessSelfToken = login(rootlessSelfUser.username(), rootlessSelfUser.password());

        String allCreatedRootName = "Data Permissions ALL Root " + UUID.randomUUID();
        postJson("/api/system/orgs", allToken.accessToken(), """
                        {"name":"%s","parentId":null,"sort":999,"status":1,"remark":"Created by ALL integration test"}
                        """.formatted(allCreatedRootName))
                .andExpect(status().isOk())
                .andExpect(successContract())
                .andExpect(jsonPath("$.data.id").isNotEmpty());
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sys_org WHERE name = ?",
                Long.class,
                allCreatedRootName
        )).isEqualTo(1L);

        String deniedRootlessName = "Data Permissions Denied Root " + UUID.randomUUID();
        postJson("/api/system/orgs", rootlessSelfToken.accessToken(), """
                        {"name":"%s","parentId":null,"sort":999,"status":1,"remark":"Must not be created"}
                        """.formatted(deniedRootlessName))
                .andExpect(status().isNotFound())
                .andExpect(exactUnifiedError("COMMON_0404", "Data not found"));
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sys_org WHERE name = ?",
                Long.class,
                deniedRootlessName
        )).isZero();

        // Scenario 10: the unknown-user login log remains hidden from every non-ALL scope above.
        assertThat(loginLogUsernames(data(orgChildrenLoginLogsResult).path("records")))
                .doesNotContain(unknownUsername);
        assertThat(loginLogUsernames(data(orgOnlyLoginLogsResult).path("records")))
                .doesNotContain(unknownUsername);
        assertThat(loginLogUsernames(data(selfLoginLogsResult).path("records")))
                .doesNotContain(unknownUsername);

        // Scenario 10b: an organization-based scope without a current organization returns COMMON_0002.
        jdbcTemplate.update(
                "UPDATE sys_user SET org_id = NULL WHERE id = ?",
                Long.valueOf(orgOnlyUser.userId())
        );
        assertThat(jdbcTemplate.queryForObject(
                "SELECT org_id FROM sys_user WHERE id = ?",
                Long.class,
                Long.valueOf(orgOnlyUser.userId())
        )).isNull();
        LoginSession rootlessOrgOnlyToken = login(orgOnlyUser.username(), orgOnlyUser.password());
        getJson(
                "/api/system/users?keyword=" + orgOnlyUser.username() + "&page=1&size=10",
                rootlessOrgOnlyToken.accessToken()
        )
                .andExpect(status().isBadRequest())
                .andExpect(exactUnifiedError("COMMON_0002", "Current user has no organization"));

        // Scenario 12: representative success and error responses keep the exact Result fields.
        MvcResult representativeSuccess = getOk(
                        "/api/system/users?keyword=dp-it-&page=1&size=10",
                        allToken.accessToken()
                )
                .andReturn();
        JsonNode successRoot = JSON.readTree(
                representativeSuccess.getResponse().getContentAsString(StandardCharsets.UTF_8)
        );
        assertThat(fieldNames(successRoot)).isEqualTo(UNIFIED_RESPONSE_FIELDS);
        assertThat(successRoot.path("code").isInt()).isTrue();
        assertThat(successRoot.path("code").asInt()).isZero();
        assertThat(successRoot.path("message").asText()).isEqualTo("success");
        assertThat(successRoot.has("data")).isTrue();
        assertThat(successRoot.path("traceId").isNull()).isTrue();

        MvcResult representativeError = getJson(
                        "/api/system/users/" + outsideUser.userId(),
                        orgChildrenToken.accessToken()
                )
                .andReturn();
        JsonNode errorRoot = JSON.readTree(
                representativeError.getResponse().getContentAsString(StandardCharsets.UTF_8)
        );
        assertThat(fieldNames(errorRoot)).isEqualTo(UNIFIED_RESPONSE_FIELDS);
        assertThat(errorRoot.path("code").asText()).isEqualTo("COMMON_0404");
        assertThat(errorRoot.path("message").asText()).isEqualTo("Data not found");
        assertThat(errorRoot.path("data").isNull()).isTrue();
        assertThat(errorRoot.path("traceId").isNull()).isTrue();
    }

    private record LoginSession(String accessToken, String userId) {
    }

    private record UserFixture(String username, String password, String userId) {
    }

    private void insertOrganization(
            Long id,
            Long parentId,
            String name,
            String path,
            Integer sort
    ) {
        jdbcTemplate.update(
                """
                INSERT INTO sys_org(id, parent_id, name, path, sort, status, remark)
                VALUES (?, ?, ?, ?, ?, 1, 'Data permissions integration fixture')
                """,
                id,
                parentId,
                name,
                path,
                sort
        );
    }

    private String createRole(String token, String code, String dataScope) throws Exception {
        MvcResult result = postOk(
                        "/api/system/roles",
                        token,
                        """
                        {"name":"Data Permissions %s","code":"%s","description":"Created by integration test","status":1,"dataScope":"%s"}
                        """.formatted(dataScope, code, dataScope)
                )
                .andExpect(jsonPath("$.data.id").isNotEmpty())
                .andExpect(jsonPath("$.data.code").value(code))
                .andExpect(jsonPath("$.data.dataScope").value(dataScope))
                .andReturn();
        return data(result).path("id").asText();
    }

    private void grantAllMenus(String token, String roleId) throws Exception {
        List<Long> menuIds = jdbcTemplate.queryForList(
                "SELECT id FROM sys_menu WHERE deleted = 0 ORDER BY id",
                Long.class
        );
        String menuIdsJson = menuIds.stream()
                .map(menuId -> "\"" + menuId + "\"")
                .collect(Collectors.joining(",", "[", "]"));
        putOk(
                        "/api/system/roles/" + roleId + "/menus",
                        token,
                        "{\"menuIds\":" + menuIdsJson + "}"
                )
                .andExpect(jsonPath("$.data").doesNotExist());
    }

    private UserFixture createUser(
            String token,
            String username,
            Long orgId,
            String roleId
    ) throws Exception {
        String password = UUID.randomUUID() + "-synthetic";
        MvcResult result = postOk(
                        "/api/system/users",
                        token,
                        """
                        {"username":"%s","nickname":"Data Permissions User","password":"%s","email":"%s@example.com","phone":"13812345678","orgId":"%s","roleIds":["%s"],"status":1,"remark":"Data permissions fixture"}
                        """.formatted(username, password, username, orgId, roleId)
                )
                .andExpect(jsonPath("$.data.id").isNotEmpty())
                .andExpect(jsonPath("$.data.username").value(username))
                .andExpect(jsonPath("$.data.orgId").value(orgId.toString()))
                .andReturn();
        return new UserFixture(username, password, data(result).path("id").asText());
    }

    private void updateOwnNickname(
            LoginSession session,
            UserFixture user,
            String nickname
    ) throws Exception {
        putJson(
                        "/api/system/users/" + user.userId(),
                        session.accessToken(),
                        """
                        {"nickname":"%s","email":"%s@example.com","phone":"13812345678","orgId":"%s","roleIds":["%s"],"remark":"Updated for operation log fixture"}
                        """.formatted(
                        nickname,
                        user.username(),
                        organizationIdForUser(user),
                        roleIdForUser(user)
                )
                )
                .andExpect(status().isOk())
                .andExpect(successContract())
                .andExpect(jsonPath("$.data.id").value(user.userId()))
                .andExpect(jsonPath("$.data.nickname").value(nickname));
    }

    private String organizationIdForUser(UserFixture user) {
        return jdbcTemplate.queryForObject(
                "SELECT org_id FROM sys_user WHERE id = ?",
                Long.class,
                Long.valueOf(user.userId())
        ).toString();
    }

    private String roleIdForUser(UserFixture user) {
        return jdbcTemplate.queryForObject(
                "SELECT role_id FROM sys_user_role WHERE user_id = ? ORDER BY id LIMIT 1",
                Long.class,
                Long.valueOf(user.userId())
        ).toString();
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

    private String operationLogsUri() {
        return "/api/system/operation-logs?keyword=dp-it-&module=用户管理&action=更新用户&page=1&size=100";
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

    private ResultActions getJson(String uri, String token) throws Exception {
        return perform(get(uri), token);
    }

    private ResultActions postJson(String uri, String token, String body) throws Exception {
        return performWithBody(post(uri), token, body);
    }

    private ResultActions putJson(String uri, String token, String body) throws Exception {
        return performWithBody(put(uri), token, body);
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
                    || !UNIFIED_RESPONSE_FIELDS.equals(fieldNames(root))
                    || !root.path("code").isInt()
                    || root.path("code").asInt() != 0
                    || !root.path("message").isTextual()
                    || !root.path("message").asText().equals("success")
                    || !root.has("data")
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
                    || !UNIFIED_RESPONSE_FIELDS.equals(fieldNames(root))
                    || !root.path("code").isTextual()
                    || !root.path("code").asText().equals(code)
                    || !root.path("message").isTextual()
                    || !root.path("message").asText().equals(message)
                    || !root.path("data").isNull()
                    || !root.path("traceId").isNull()) {
                throw new AssertionError("Unexpected unified error body: " + root);
            }
            assertThat(result.getResponse().getContentType()).isNotNull();
            assertThat(result.getResponse().getContentType()).contains("application/json");
        };
    }

    private Set<String> fieldNames(JsonNode root) {
        Set<String> names = new LinkedHashSet<>();
        root.fieldNames().forEachRemaining(names::add);
        return names;
    }

    private static JsonNode data(MvcResult result) throws Exception {
        return JSON.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .path("data");
    }

    private static Set<String> usernames(JsonNode records) {
        Set<String> values = new LinkedHashSet<>();
        records.forEach(record -> values.add(record.path("username").asText()));
        return values;
    }

    private static Set<String> loginLogUsernames(JsonNode records) {
        Set<String> values = new LinkedHashSet<>();
        records.forEach(record -> values.add(record.path("username").asText()));
        return values;
    }

    private static Set<String> operationLogUsernames(JsonNode records) {
        Set<String> values = new LinkedHashSet<>();
        records.forEach(record -> values.add(record.path("username").asText()));
        return values;
    }

    private static Set<String> organizationPaths(JsonNode organizations) {
        Set<String> paths = new LinkedHashSet<>();
        collectOrganizationPaths(organizations, paths);
        return paths;
    }

    private static void collectOrganizationPaths(JsonNode organizations, Set<String> paths) {
        for (JsonNode organization : organizations) {
            paths.add(organization.path("path").asText());
            collectOrganizationPaths(organization.path("children"), paths);
        }
    }
}
