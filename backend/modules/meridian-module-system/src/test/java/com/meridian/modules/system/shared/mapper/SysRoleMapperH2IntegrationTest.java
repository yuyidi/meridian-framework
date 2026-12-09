package com.meridian.modules.system.shared.mapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.baomidou.mybatisplus.spring.MybatisSqlSessionFactoryBean;
import com.meridian.modules.system.role.dto.RoleCreateRequest;
import com.meridian.modules.system.role.dto.RoleUpdateRequest;
import com.meridian.modules.system.shared.entity.SysRoleEntity;
import com.meridian.modules.system.role.service.SystemRoleAdminService;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.UUID;
import javax.sql.DataSource;
import org.apache.ibatis.session.SqlSessionFactory;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

class SysRoleMapperH2IntegrationTest {

    @Test
    void deleteTombstonesCodeAndAllowsCodeReuse() throws Exception {
        MapperFixture fixture = createFixture();
        SystemRoleAdminService service = fixture.service();

        service.create(new RoleCreateRequest("Manager", "MANAGER", "Operations lead", 1, null));
        Long roleId = fixture.firstRoleId();
        service.delete(roleId);

        assertThat(fixture.roleMapper().selectById(roleId)).isNull();
        try (Connection connection = fixture.dataSource().getConnection();
                PreparedStatement query = connection.prepareStatement(
                        "SELECT code, description, remark, deleted FROM sys_role WHERE id = ?")) {
            query.setLong(1, roleId);
            try (ResultSet result = query.executeQuery()) {
                assertThat(result.next()).isTrue();
                assertThat(result.getString("code")).isEqualTo(tombstoneOf(roleId, "MANAGER"));
                assertThat(result.getString("remark")).isEqualTo("MANAGER");
                assertThat(result.getString("description")).isEqualTo("Operations lead");
                assertThat(result.getInt("deleted")).isEqualTo(1);
            }
        }

        service.create(new RoleCreateRequest("New Manager", "MANAGER", null, 1, null));
        assertThat(fixture.roleMapper().selectList(null))
                .extracting(SysRoleEntity::getCode)
                .containsExactly("MANAGER");
    }

    @Test
    void updateClearsDescriptionToNullWithoutTouchingCode() throws Exception {
        MapperFixture fixture = createFixture();
        SystemRoleAdminService service = fixture.service();

        service.create(new RoleCreateRequest("Manager", "MANAGER", "Old description", 1, null));
        Long roleId = fixture.firstRoleId();

        service.update(roleId, new RoleUpdateRequest("Renamed Manager", null, 1, null));

        try (Connection connection = fixture.dataSource().getConnection();
                PreparedStatement query = connection.prepareStatement(
                        "SELECT name, code, description, status, deleted FROM sys_role WHERE id = ?")) {
            query.setLong(1, roleId);
            try (ResultSet result = query.executeQuery()) {
                assertThat(result.next()).isTrue();
                assertThat(result.getString("name")).isEqualTo("Renamed Manager");
                assertThat(result.getString("code")).isEqualTo("MANAGER");
                assertThat(result.getString("description")).isNull();
                assertThat(result.getInt("status")).isEqualTo(1);
                assertThat(result.getInt("deleted")).isEqualTo(0);
            }
        }
    }

    @Test
    void deleteRollsBackMenuLinksWhenTombstoneFails() throws Exception {
        MapperFixture fixture = createFixture();
        SystemRoleAdminService service = fixture.service();

        service.create(new RoleCreateRequest("Manager", "MANAGER", null, 1, null));
        Long roleId = fixture.firstRoleId();
        fixture.insertMenuLink(roleId, 100L);
        fixture.insertMenuLink(roleId, 101L);
        // Seed a colliding active code so the tombstone UPDATE violates the unique constraint.
        fixture.roleMapper().insert(role(999L, "Tombstone Squatter", "DEL_" + roleId + "_MANAGER"));

        assertThatThrownBy(() -> service.delete(roleId)).isInstanceOf(RuntimeException.class);

        try (Connection connection = fixture.dataSource().getConnection();
                PreparedStatement roleQuery = connection.prepareStatement(
                        "SELECT code, deleted FROM sys_role WHERE id = ?");
                PreparedStatement linkQuery = connection.prepareStatement(
                        "SELECT COUNT(*) FROM sys_role_menu WHERE role_id = ?")) {
            roleQuery.setLong(1, roleId);
            try (ResultSet result = roleQuery.executeQuery()) {
                assertThat(result.next()).isTrue();
                assertThat(result.getString("code")).isEqualTo("MANAGER");
                assertThat(result.getInt("deleted")).isEqualTo(0);
            }
            linkQuery.setLong(1, roleId);
            try (ResultSet result = linkQuery.executeQuery()) {
                assertThat(result.next()).isTrue();
                assertThat(result.getInt(1)).isEqualTo(2);
            }
        }
    }

    private static String tombstoneOf(Long roleId, String code) {
        String raw = "DEL_" + roleId + "_" + code;
        return raw.length() <= 64 ? raw : raw.substring(0, 64);
    }

    private MapperFixture createFixture() throws Exception {
        JdbcDataSource dataSource = new JdbcDataSource();
        dataSource.setURL("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1");
        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement()) {
            statement.execute("""
                    CREATE TABLE sys_role (
                      id BIGINT NOT NULL PRIMARY KEY,
                      name VARCHAR(64) NOT NULL,
                      code VARCHAR(64) NOT NULL,
                      description VARCHAR(500) NULL,
                      created_by BIGINT NULL,
                      created_at TIMESTAMP NULL,
                      updated_by BIGINT NULL,
                      updated_at TIMESTAMP NULL,
                      status TINYINT NOT NULL DEFAULT 1,
                      data_scope TINYINT NOT NULL DEFAULT 4,
                      remark VARCHAR(500) NULL,
                      deleted TINYINT NOT NULL DEFAULT 0,
                      CONSTRAINT uk_sys_role_code UNIQUE(code)
                    )
                    """);
            statement.execute("""
                    CREATE TABLE sys_role_menu (
                      id BIGINT NOT NULL PRIMARY KEY,
                      role_id BIGINT NOT NULL,
                      menu_id BIGINT NOT NULL,
                      CONSTRAINT fk_sys_role_menu_role FOREIGN KEY (role_id) REFERENCES sys_role(id)
                    )
                    """);
            statement.execute("""
                    CREATE TABLE sys_user (
                      id BIGINT NOT NULL PRIMARY KEY,
                      status TINYINT NOT NULL DEFAULT 1,
                      deleted TINYINT NOT NULL DEFAULT 0
                    )
                    """);
            statement.execute("""
                    CREATE TABLE sys_user_role (
                      id BIGINT NOT NULL PRIMARY KEY,
                      user_id BIGINT NOT NULL,
                      role_id BIGINT NOT NULL
                    )
                    """);
        }
        MybatisSqlSessionFactoryBean factoryBean = new MybatisSqlSessionFactoryBean();
        factoryBean.setDataSource(dataSource);
        SqlSessionFactory factory = factoryBean.getObject();
        factory.getConfiguration().addMapper(SysRoleMapper.class);
        SysRoleMapper roleMapper = new SqlSessionTemplate(factory).getMapper(SysRoleMapper.class);
        SystemRoleAdminService service = new SystemRoleAdminService(
                roleMapper,
                new TransactionTemplate(new DataSourceTransactionManager(dataSource))
        );
        return new MapperFixture(dataSource, roleMapper, service);
    }

    private SysRoleEntity role(Long id, String name, String code) {
        SysRoleEntity entity = new SysRoleEntity();
        entity.setId(id);
        entity.setName(name);
        entity.setCode(code);
        entity.setStatus(1);
        entity.setDeleted(0);
        return entity;
    }

    private record MapperFixture(
            DataSource dataSource,
            SysRoleMapper roleMapper,
            SystemRoleAdminService service
    ) {

        Long firstRoleId() throws Exception {
            try (Connection connection = dataSource().getConnection();
                    PreparedStatement query = connection.prepareStatement(
                            "SELECT id FROM sys_role ORDER BY id LIMIT 1");
                    ResultSet result = query.executeQuery()) {
                assertThat(result.next()).isTrue();
                return result.getLong(1);
            }
        }

        void insertMenuLink(Long roleId, Long menuId) throws Exception {
            try (Connection connection = dataSource().getConnection();
                    PreparedStatement insert = connection.prepareStatement(
                            "INSERT INTO sys_role_menu(id, role_id, menu_id) VALUES (?, ?, ?)")) {
                insert.setLong(1, menuId);
                insert.setLong(2, roleId);
                insert.setLong(3, menuId);
                assertThat(insert.executeUpdate()).isEqualTo(1);
            }
        }
    }
}
