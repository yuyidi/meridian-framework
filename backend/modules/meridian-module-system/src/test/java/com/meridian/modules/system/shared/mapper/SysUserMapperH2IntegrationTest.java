package com.meridian.modules.system.shared.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.MybatisSqlSessionFactoryBean;
import com.meridian.modules.system.shared.entity.SysUserEntity;
import com.meridian.modules.system.shared.model.DataScope;
import com.meridian.modules.system.shared.model.DataScopeContext;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import javax.sql.DataSource;
import org.apache.ibatis.session.SqlSessionFactory;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mybatis.spring.SqlSessionTemplate;

class SysUserMapperH2IntegrationTest {

    @Test
    void duplicateUsernameCountsEveryHistoricalRow() throws Exception {
        MapperFixture fixture = createFixture();
        // The production schema has a global username unique index. Drop it here so the
        // fixture can seed a historical soft-deleted row and test the count predicate.
        try (Connection connection = fixture.dataSource().getConnection();
                Statement statement = connection.createStatement()) {
            statement.execute("ALTER TABLE sys_user DROP CONSTRAINT uk_sys_user_username");
        }
        insertUser(fixture, 1L, "alice", 1, 0);
        insertUser(fixture, 2L, "alice", 1, 1);

        assertThat(fixture.userMapper().countDuplicateUsername("alice", null)).isEqualTo(2);
        assertThat(fixture.userMapper().countDuplicateUsername("alice", 2L)).isEqualTo(1);
        assertThat(fixture.userMapper().countDuplicateUsername("bob", null)).isZero();
    }

    @Test
    void administrationUserScopesReturnExactRows() throws Exception {
        MapperFixture fixture = createFixture();
        insertOrg(fixture, 7L, null, "/root");
        insertOrg(fixture, 8L, 7L, "/root/child");
        insertOrg(fixture, 9L, null, "/sibling");
        insertUser(fixture, 50L, "own", 1, 0, 7L);
        insertUser(fixture, 60L, "descendant", 1, 0, 8L);
        insertUser(fixture, 61L, "sibling", 1, 0, 9L);
        insertUser(fixture, 62L, "without-org", 1, 0, null);
        insertUser(fixture, 63L, "deleted", 1, 1, 7L);

        assertThat(administrationUserIds(fixture, DataScope.ALL))
                .containsExactly(62L, 61L, 60L, 50L);
        assertThat(administrationUserIds(fixture, DataScope.ORG_AND_CHILDREN))
                .containsExactly(60L, 50L);
        assertThat(administrationUserIds(fixture, DataScope.ORG_ONLY))
                .containsExactly(50L);
        assertThat(administrationUserIds(fixture, DataScope.SELF))
                .containsExactly(50L);
    }

    private List<Long> administrationUserIds(MapperFixture fixture, DataScope scope) {
        return administrationUserIds(fixture, scope, "/root");
    }

    private List<Long> administrationUserIds(
            MapperFixture fixture,
            DataScope scope,
            String organizationPath
    ) {
        return fixture.userMapper()
                .selectAdministrationUsers(
                        new Page<>(1L, 20L),
                        null,
                        null,
                        new DataScopeContext(50L, 7L, organizationPath, scope)
                )
                .getRecords()
                .stream()
                .map(SysUserEntity::getId)
                .toList();
    }

    @ParameterizedTest(name = "[{index}] {0}")
    @MethodSource("escapeBoundaryCases")
    void administrationUserScopeTreatsEachPathWildcardAsLiteral(
            String escapedCharacter,
            String rootPath,
            String descendantPath,
            String siblingPath
    ) throws Exception {
        MapperFixture fixture = createFixture();
        insertOrg(fixture, 7L, null, rootPath);
        insertOrg(fixture, 8L, 7L, descendantPath);
        insertOrg(fixture, 9L, null, siblingPath);
        insertUser(fixture, 50L, "literal-current", 1, 0, 7L);
        insertUser(fixture, 60L, "literal-child", 1, 0, 8L);
        insertUser(fixture, 61L, "wildcard-sibling", 1, 0, 9L);

        assertThat(administrationUserIds(fixture, DataScope.ORG_AND_CHILDREN, rootPath))
                .as("%s must be literal", escapedCharacter)
                .containsExactly(60L, 50L);
    }

    private static Stream<Arguments> escapeBoundaryCases() {
        return Stream.of(
                Arguments.of("%", "/r%t", "/r%t/3", "/rxt"),
                Arguments.of("_", "/r_t", "/r_t/3", "/rxt"),
                Arguments.of("|", "/r|", "/r|3", "/r%")
        );
    }

    @Test
    void superAdminRoleLookupIgnoresTargetUserStatus() throws Exception {
        MapperFixture fixture = createFixture();
        insertUser(fixture, 1L, "disabled-admin", 0, 0);
        fixture.roleMapper().insert(role(1L, "SUPER_ADMIN"));
        fixture.insertUserRole(1L, 1L);

        List<String> codes = fixture.roleMapper().selectRoleCodesIgnoringUserStatus(1L);

        assertThat(codes).containsExactly("SUPER_ADMIN");
    }

    private void insertUser(
            MapperFixture fixture,
            Long id,
            String username,
            Integer status,
            Integer deleted,
            Long organizationId
    ) throws Exception {
        try (Connection connection = fixture.dataSource().getConnection();
                PreparedStatement statement = connection.prepareStatement("""
                        INSERT INTO sys_user(id, username, password_hash, nickname, status, deleted, org_id)
                        VALUES (?, ?, ?, ?, ?, ?, ?)
                        """)) {
            statement.setLong(1, id);
            statement.setString(2, username);
            statement.setString(3, "password-hash");
            statement.setString(4, username);
            statement.setInt(5, status);
            statement.setInt(6, deleted);
            if (organizationId == null) {
                statement.setNull(7, java.sql.Types.BIGINT);
            } else {
                statement.setLong(7, organizationId);
            }
            assertThat(statement.executeUpdate()).isEqualTo(1);
        }
    }

    private void insertUser(MapperFixture fixture, Long id, String username, Integer status, Integer deleted)
            throws Exception {
        insertUser(fixture, id, username, status, deleted, null);
    }

    private void insertOrg(MapperFixture fixture, Long id, Long parentId, String path) throws Exception {
        try (Connection connection = fixture.dataSource().getConnection();
                PreparedStatement statement = connection.prepareStatement("""
                        INSERT INTO sys_org(id, parent_id, name, path, sort, status, deleted)
                        VALUES (?, ?, ?, ?, 0, 1, 0)
                        """)) {
            statement.setLong(1, id);
            if (parentId == null) {
                statement.setNull(2, java.sql.Types.BIGINT);
            } else {
                statement.setLong(2, parentId);
            }
            statement.setString(3, path);
            statement.setString(4, path);
            assertThat(statement.executeUpdate()).isEqualTo(1);
        }
    }

    private MapperFixture createFixture() throws Exception {
        JdbcDataSource dataSource = new JdbcDataSource();
        dataSource.setURL("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1");
        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement()) {
            statement.execute("""
                    CREATE TABLE sys_org (
                      id BIGINT NOT NULL PRIMARY KEY,
                      parent_id BIGINT NULL,
                      name VARCHAR(128) NOT NULL,
                      path VARCHAR(512) NOT NULL,
                      sort INT NOT NULL DEFAULT 0,
                      status TINYINT NOT NULL DEFAULT 1,
                      deleted TINYINT NOT NULL DEFAULT 0
                    )
                    """);
            statement.execute("""
                    CREATE TABLE sys_user (
                      id BIGINT NOT NULL PRIMARY KEY,
                      username VARCHAR(64) NOT NULL,
                      password_hash VARCHAR(100) NOT NULL,
                      nickname VARCHAR(64) NOT NULL,
                      email VARCHAR(128) NULL,
                      phone VARCHAR(32) NULL,
                      org_id BIGINT NULL,
                      avatar_url VARCHAR(512) NULL,
                      last_login_at TIMESTAMP NULL,
                      created_by BIGINT NULL,
                      created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
                      updated_by BIGINT NULL,
                      updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
                      status TINYINT NOT NULL DEFAULT 1,
                      remark VARCHAR(500) NULL,
                      deleted TINYINT NOT NULL DEFAULT 0,
                      CONSTRAINT uk_sys_user_username UNIQUE(username)
                    )
                    """);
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
                      remark VARCHAR(500) NULL,
                      deleted TINYINT NOT NULL DEFAULT 0,
                      CONSTRAINT uk_sys_role_code UNIQUE(code)
                    )
                    """);
            statement.execute("""
                    CREATE TABLE sys_user_role (
                      id BIGINT NOT NULL PRIMARY KEY,
                      user_id BIGINT NOT NULL,
                      role_id BIGINT NOT NULL,
                      created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
                      CONSTRAINT fk_sys_user_role_user FOREIGN KEY (user_id) REFERENCES sys_user(id),
                      CONSTRAINT fk_sys_user_role_role FOREIGN KEY (role_id) REFERENCES sys_role(id)
                    )
                    """);
        }
        MybatisSqlSessionFactoryBean factoryBean = new MybatisSqlSessionFactoryBean();
        factoryBean.setDataSource(dataSource);
        SqlSessionFactory factory = factoryBean.getObject();
        factory.getConfiguration().addMapper(SysUserMapper.class);
        factory.getConfiguration().addMapper(SysRoleMapper.class);
        SqlSessionTemplate template = new SqlSessionTemplate(factory);
        return new MapperFixture(dataSource, template.getMapper(SysUserMapper.class), template.getMapper(SysRoleMapper.class));
    }

    private com.meridian.modules.system.shared.entity.SysRoleEntity role(Long id, String code) {
        com.meridian.modules.system.shared.entity.SysRoleEntity entity =
                new com.meridian.modules.system.shared.entity.SysRoleEntity();
        entity.setId(id);
        entity.setName(code);
        entity.setCode(code);
        entity.setStatus(1);
        entity.setDeleted(0);
        return entity;
    }

    private record MapperFixture(
            DataSource dataSource,
            SysUserMapper userMapper,
            SysRoleMapper roleMapper
    ) {
        void insertUserRole(Long userId, Long roleId) throws Exception {
            try (Connection connection = dataSource().getConnection();
                    PreparedStatement statement = connection.prepareStatement(
                            "INSERT INTO sys_user_role(id, user_id, role_id) VALUES (?, ?, ?)")) {
                statement.setLong(1, userId);
                statement.setLong(2, userId);
                statement.setLong(3, roleId);
                assertThat(statement.executeUpdate()).isEqualTo(1);
            }
        }
    }
}
