package com.meridian.server.rbac;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.meridian.platform.security.jwt.JwtTokenService;
import com.meridian.platform.security.permission.PermissionProvider;
import jakarta.servlet.http.Cookie;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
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
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

@SpringBootTest(properties = {
        "spring.flyway.enabled=true",
        "spring.flyway.community-db-support-enabled=true",
        "meridian.security.initial-admin.enabled=false"
})
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@Testcontainers
class RbacRoleContractIntegrationTests {
    private static final long ORDINARY_USER_ID = 91_000L;
    private static final long SUPER_USER_ID = 92_000L;
    private static final String USERNAME = "rbac-snapshot-user";
    private static final String PASSWORD = "rbac-snapshot-password-123";
    private static final ObjectMapper JSON = new ObjectMapper();

    @Container
    static MySQLContainer<?> mysql = new MySQLContainer<>("mysql:8.0")
            .withDatabaseName("meridian_rbac_role_contract")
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

    @Autowired
    private PermissionProvider permissionProvider;

    @Autowired
    private JwtTokenService jwtTokenService;

    @BeforeEach
    void insertFixtures() {
        jdbcTemplate.update("DELETE FROM sys_refresh_token WHERE user_id IN (?, ?)", ORDINARY_USER_ID, SUPER_USER_ID);
        jdbcTemplate.update("DELETE FROM sys_user_role WHERE user_id IN (?, ?)", ORDINARY_USER_ID, SUPER_USER_ID);
        jdbcTemplate.update("DELETE FROM sys_user WHERE id IN (?, ?)", ORDINARY_USER_ID, SUPER_USER_ID);
        jdbcTemplate.update(
                """
                INSERT INTO sys_user(
                    id, username, password_hash, nickname, org_id, status, deleted
                )
                VALUES (?, ?, ?, ?, ?, 1, 0)
                """,
                ORDINARY_USER_ID,
                USERNAME,
                passwordEncoder.encode(PASSWORD),
                "RBAC Snapshot User",
                1L
        );
        jdbcTemplate.update(
                """
                INSERT INTO sys_user(
                    id, username, password_hash, nickname, org_id, status, deleted
                )
                VALUES (?, ?, ?, ?, ?, 1, 0)
                """,
                SUPER_USER_ID,
                "rbac-snapshot-super-user",
                passwordEncoder.encode(PASSWORD),
                "RBAC Snapshot Super User",
                1L
        );
        jdbcTemplate.update(
                "INSERT INTO sys_user_role(id, user_id, role_id) VALUES (?, ?, ?)",
                91_000L,
                ORDINARY_USER_ID,
                2L
        );
        jdbcTemplate.update(
                "INSERT INTO sys_user_role(id, user_id, role_id) VALUES (?, ?, ?)",
                92_000L,
                SUPER_USER_ID,
                1L
        );
    }

    @Test
    void builtInRolesHaveExactPermissionSets() {
        Set<String> userPermissions = rolePermissions("USER");
        Set<String> systemAdminPermissions = rolePermissions("SYSTEM_ADMIN");
        Set<String> activePermissions = activePermissions();
        Set<String> superAdminPermissions = permissionProvider.loadPermissions(SUPER_USER_ID);

        assertThat(userPermissions).isEqualTo(Set.of("profile:self:view"));
        Set<String> expectedSystemAdminPermissions = activePermissions.stream()
                .filter(permission -> !"profile:self:change-password".equals(permission))
                .collect(Collectors.toCollection(LinkedHashSet::new));
        assertThat(systemAdminPermissions).isEqualTo(expectedSystemAdminPermissions);
        assertThat(superAdminPermissions).isEqualTo(activePermissions);
    }

    @Test
    void tokenAuthoritiesRemainStableUntilRefresh() throws Exception {
        MvcResult loginResult = login();
        String oldToken = accessToken(loginResult);
        Set<String> oldAuthorities = authorities(oldToken);

        assertThat(oldAuthorities).containsExactlyInAnyOrder(
                "ROLE_USER",
                "PERMISSION_profile:self:view"
        );

        jdbcTemplate.update("DELETE FROM sys_user_role WHERE user_id = ?", ORDINARY_USER_ID);
        jdbcTemplate.update(
                "INSERT INTO sys_user_role(id, user_id, role_id) VALUES (?, ?, ?)",
                91_001L,
                ORDINARY_USER_ID,
                3L
        );

        assertThat(authorities(oldToken)).isEqualTo(oldAuthorities);

        String refreshToken = refreshToken(loginResult);
        MvcResult refreshResult = mockMvc.perform(post("/api/auth/refresh")
                        .header("X-Meridian-Refresh", "1")
                        .cookie(new Cookie("meridian_refresh_token", refreshToken))
                        .accept(MediaType.APPLICATION_JSON))
                .andReturn();
        String refreshedToken = accessToken(refreshResult);
        Set<String> refreshedAuthorities = authorities(refreshedToken);
        Set<String> expectedAuthorities = new LinkedHashSet<>();
        expectedAuthorities.add("ROLE_SYSTEM_ADMIN");
        activePermissions().stream()
                .filter(permission -> !"profile:self:change-password".equals(permission))
                .forEach(permission -> expectedAuthorities.add("PERMISSION_" + permission));

        assertThat(refreshedAuthorities).isEqualTo(expectedAuthorities);
    }

    private Set<String> rolePermissions(String roleCode) {
        return new LinkedHashSet<>(jdbcTemplate.queryForList(
                """
                SELECT DISTINCT m.permission
                FROM sys_menu m
                JOIN sys_role_menu rm ON rm.menu_id = m.id
                JOIN sys_role r ON r.id = rm.role_id
                WHERE r.code = ?
                  AND m.deleted = 0
                  AND m.status = 1
                  AND m.permission IS NOT NULL
                  AND r.deleted = 0
                  AND r.status = 1
                ORDER BY m.permission
                """,
                String.class,
                roleCode
        ));
    }

    private Set<String> activePermissions() {
        return new LinkedHashSet<>(jdbcTemplate.queryForList(
                """
                SELECT DISTINCT permission
                FROM sys_menu
                WHERE deleted = 0
                  AND status = 1
                  AND permission IS NOT NULL
                ORDER BY permission
                """,
                String.class
        ));
    }

    private MvcResult login() throws Exception {
        return mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"%s","password":"%s"}
                                """.formatted(USERNAME, PASSWORD)))
                .andReturn();
    }

    private String accessToken(MvcResult result) throws Exception {
        JsonNode root = JSON.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
        return root.path("data").path("accessToken").asText();
    }

    private String refreshToken(MvcResult result) {
        Cookie cookie = result.getResponse().getCookie("meridian_refresh_token");
        assertThat(cookie).isNotNull();
        return cookie.getValue();
    }

    private Set<String> authorities(String token) {
        List<String> claim = jwtTokenService.parseAccessJwt(token).getClaimAsStringList("authorities");
        assertThat(claim).isNotNull();
        return claim.stream().collect(Collectors.toCollection(LinkedHashSet::new));
    }
}
