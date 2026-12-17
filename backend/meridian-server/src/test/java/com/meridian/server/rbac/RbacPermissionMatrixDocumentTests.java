package com.meridian.server.rbac;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {
        "spring.flyway.enabled=true",
        "spring.flyway.community-db-support-enabled=true",
        "meridian.security.initial-admin.enabled=false"
})
@ActiveProfiles("dev")
@Testcontainers
class RbacPermissionMatrixDocumentTests {
    private static final Path MATRIX_PATH = Path.of("..", "..", "docs", "rbac-permission-matrix.md");

    @Container
    static MySQLContainer<?> mysql = new MySQLContainer<>("mysql:8.0")
            .withDatabaseName("meridian_rbac_permission_matrix")
            .withUsername("meridian")
            .withPassword("meridian-test-password");

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", mysql::getJdbcUrl);
        registry.add("spring.datasource.username", mysql::getUsername);
        registry.add("spring.datasource.password", mysql::getPassword);
    }

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping handlerMapping;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void permissionMatrixDocumentMatchesGeneratedContract() throws Exception {
        List<RbacEndpointContract> endpoints = RbacEndpointContract.from(handlerMapping);
        Set<String> activePermissions = activePermissions();
        Set<String> userPermissions = rolePermissions("USER");
        Set<String> systemAdminPermissions = rolePermissions("SYSTEM_ADMIN");
        Set<String> superAdminPermissions = activePermissions;

        String expected = renderMatrix(
                endpoints,
                userPermissions,
                systemAdminPermissions,
                superAdminPermissions
        );

        if (Boolean.getBoolean("updateRbacMatrix")) {
            Files.createDirectories(MATRIX_PATH.getParent());
            Files.writeString(MATRIX_PATH, expected, StandardCharsets.UTF_8);
        }

        assertThat(Files.readString(MATRIX_PATH, StandardCharsets.UTF_8))
                .isEqualToNormalizingNewlines(expected);
    }

    private String renderMatrix(
            List<RbacEndpointContract> endpoints,
            Set<String> userPermissions,
            Set<String> systemAdminPermissions,
            Set<String> superAdminPermissions
    ) {
        StringBuilder builder = new StringBuilder();
        builder.append("# RBAC Permission Matrix\n\n");
        builder.append("This document is generated from Spring MVC handler mappings and Flyway-seeded RBAC data.\n\n");
        builder.append("Regenerate it with:\n\n");
        builder.append("```bash\n./scripts/update-rbac-permission-matrix.sh\n```\n\n");
        builder.append("## API permission matrix\n\n");
        builder.append("| Method | Path | Permission |\n| --- | --- | --- |\n");
        endpoints.forEach(endpoint -> builder.append("| ")
                .append(endpoint.httpMethod())
                .append(" | ")
                .append(endpoint.path())
                .append(" | ")
                .append(endpoint.permission() == null ? "—" : "`" + endpoint.permission() + "`")
                .append(" |\n"));
        builder.append("\n## Built-in role permission matrix\n\n");
        appendRole(builder, "USER", userPermissions);
        appendRole(builder, "SYSTEM_ADMIN", systemAdminPermissions);
        appendRole(builder, "SUPER_ADMIN", superAdminPermissions);
        builder.append("## Token snapshot semantics\n\n");
        builder.append("Access tokens embed the role and permission authorities that were current at login or refresh. ");
        builder.append("Role and permission changes take effect after refresh or access-token expiry.\n");
        return builder.toString();
    }

    private void appendRole(StringBuilder builder, String role, Set<String> permissions) {
        builder.append("### ").append(role).append("\n\n");
        if (permissions.isEmpty()) {
            builder.append("- None\n\n");
            return;
        }
        permissions.forEach(permission -> builder.append("- `").append(permission).append("`\n"));
        builder.append('\n');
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

    private Set<String> rolePermissions(String roleCode) {
        return jdbcTemplate.queryForList(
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
        ).stream().collect(Collectors.toCollection(LinkedHashSet::new));
    }
}
