package com.meridian.server.rbac;

import com.meridian.platform.security.permission.PermissionCodeValidator;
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
class RbacContractIntegrationTests {
    @Container
    static MySQLContainer<?> mysql = new MySQLContainer<>("mysql:8.0")
            .withDatabaseName("meridian_rbac_contract")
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
    void moduleEndpointsDeclarePermissionsOnlyOnPublicPersonalOrProtectedPaths() {
        List<RbacEndpointContract> endpoints = RbacEndpointContract.from(handlerMapping);

        assertThat(endpoints).isNotEmpty();
        assertThat(endpoints.stream().filter(endpoint -> endpoint.category() == RbacEndpointCategory.PUBLIC))
                .extracting(RbacEndpointContract::path)
                .containsExactlyInAnyOrder("/api/auth/login", "/api/auth/refresh", "/api/auth/logout");
        assertThat(endpoints.stream().filter(endpoint -> endpoint.category() == RbacEndpointCategory.PERSONAL))
                .extracting(RbacEndpointContract::path)
                .containsExactlyInAnyOrder("/api/me/menus", "/api/me/permissions");

        endpoints.forEach(endpoint -> {
            if (endpoint.category() == RbacEndpointCategory.RBAC_PROTECTED) {
                assertThat(endpoint.permission())
                        .as("%s must declare an RBAC permission", endpoint.handler())
                        .isNotBlank();
                assertThat(PermissionCodeValidator.isValid(endpoint.permission()))
                        .as("%s must use a valid permission code", endpoint.handler())
                        .isTrue();
            } else {
                assertThat(endpoint.permission())
                        .as("%s must not declare an RBAC permission", endpoint.handler())
                        .isNull();
            }
        });
    }

    @Test
    void controllerPermissionsMatchActiveMenuPermissions() {
        Set<String> controllerPermissions = RbacEndpointContract.from(handlerMapping).stream()
                .filter(endpoint -> endpoint.category() == RbacEndpointCategory.RBAC_PROTECTED)
                .map(RbacEndpointContract::permission)
                .collect(Collectors.toCollection(LinkedHashSet::new));

        Set<String> menuPermissions = new LinkedHashSet<>(jdbcTemplate.queryForList(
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

        assertThat(controllerPermissions)
                .as("Controller permissions and active sys_menu permissions must match exactly")
                .isEqualTo(menuPermissions);
    }
}
