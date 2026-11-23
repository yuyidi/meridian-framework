package com.meridian.server;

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
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItems;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
    "spring.flyway.enabled=true",
    "spring.flyway.community-db-support-enabled=true",
        "meridian.security.initial-admin.enabled=false"
})
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@Testcontainers
class MeridianServerApplicationTests {
    @Container
    static MySQLContainer<?> mysql = new MySQLContainer<>("mysql:8.0");

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", mysql::getJdbcUrl);
        registry.add("spring.datasource.username", mysql::getUsername);
        registry.add("spring.datasource.password", mysql::getPassword);
    }

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private MockMvc mockMvc;

    @Test
    void flywayCreatesTenCoreTables() {
        Integer count = jdbcTemplate.queryForObject("""
            SELECT COUNT(*) FROM information_schema.tables
            WHERE table_schema = DATABASE()
              AND table_name IN ('sys_org','sys_user','sys_role','sys_menu',
                'sys_user_role','sys_role_menu','sys_config','sys_login_log',
                'sys_operation_log','sys_refresh_token')
            """, Integer.class);
        assertThat(count).isEqualTo(10);
    }

    @Test
    void schemaDefinesRepresentativeUniqueKeysAndForeignKeys() {
        Integer uniqueKeys = jdbcTemplate.queryForObject("""
            SELECT COUNT(DISTINCT constraint_name)
            FROM information_schema.table_constraints
            WHERE constraint_schema = DATABASE()
              AND table_name IN ('sys_user', 'sys_role')
              AND constraint_type = 'UNIQUE'
            """, Integer.class);
        Integer foreignKeys = jdbcTemplate.queryForObject("""
            SELECT COUNT(DISTINCT constraint_name)
            FROM information_schema.key_column_usage
            WHERE constraint_schema = DATABASE()
              AND table_name IN ('sys_user_role', 'sys_role_menu')
              AND referenced_table_name IS NOT NULL
            """, Integer.class);
        assertThat(uniqueKeys).isEqualTo(2);
        assertThat(foreignKeys).isEqualTo(4);
    }

    @Test
    void allCoreTablesUseMysqlUtf8mb4Collation() {
        Integer count = jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM information_schema.tables
            WHERE table_schema = DATABASE()
              AND table_name IN ('sys_org','sys_user','sys_role','sys_menu',
                'sys_user_role','sys_role_menu','sys_config','sys_login_log',
                'sys_operation_log','sys_refresh_token')
              AND engine = 'InnoDB'
              AND table_collation = 'utf8mb4_0900_ai_ci'
            """, Integer.class);
        assertThat(count).isEqualTo(10);
    }

    @Test
    void healthApiReturnsExactUnifiedJsonContract() throws Exception {
        mockMvc.perform(get("/api/health").accept(MediaType.APPLICATION_JSON))
            .andExpect(status().isOk())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
            .andExpect(content().json("""
                {
                  "code": 0,
                  "message": "success",
                  "data": {"service": "meridian-framework", "status": "UP"},
                  "traceId": null
                }
                """, true))
            .andExpect(jsonPath("$.code").value(0));
    }

    @Test
    void actuatorHealthIsAvailable() throws Exception {
        mockMvc.perform(get("/actuator/health").accept(MediaType.APPLICATION_JSON))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("UP"))
            .andExpect(jsonPath("$.groups").value(hasItems("liveness", "readiness")));
    }

    @Test
    void openApiDocumentsMeridianTitle() throws Exception {
        mockMvc.perform(get("/v3/api-docs").accept(MediaType.APPLICATION_JSON))
            .andExpect(status().isOk())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.info.title").value("Meridian Framework API"));
    }
}
