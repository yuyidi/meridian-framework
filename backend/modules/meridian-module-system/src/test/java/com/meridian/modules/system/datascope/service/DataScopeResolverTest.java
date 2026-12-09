package com.meridian.modules.system.datascope.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.baomidou.mybatisplus.spring.MybatisSqlSessionFactoryBean;
import com.meridian.modules.system.shared.mapper.SysOrgMapper;
import com.meridian.modules.system.shared.mapper.SysRoleMapper;
import com.meridian.modules.system.shared.model.DataScope;
import com.meridian.modules.system.shared.model.DataScopeContext;
import com.meridian.platform.core.error.StandardErrorCode;
import com.meridian.platform.core.exception.BusinessException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.util.UUID;
import javax.sql.DataSource;
import org.apache.ibatis.session.SqlSessionFactory;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.SqlSessionTemplate;

class DataScopeResolverTest {

    private static final long USER_ID = 100L;
    private static final long ORG_ID = 200L;

    @Test
    void enumDefinesAndMapsBindingCodes() {
        assertThat(DataScope.ALL.getCode()).isEqualTo(1);
        assertThat(DataScope.ORG_AND_CHILDREN.getCode()).isEqualTo(2);
        assertThat(DataScope.ORG_ONLY.getCode()).isEqualTo(3);
        assertThat(DataScope.SELF.getCode()).isEqualTo(4);

        assertThat(DataScope.fromCode(1)).isEqualTo(DataScope.ALL);
        assertThat(DataScope.fromCode(2)).isEqualTo(DataScope.ORG_AND_CHILDREN);
        assertThat(DataScope.fromCode(3)).isEqualTo(DataScope.ORG_ONLY);
        assertThat(DataScope.fromCode(4)).isEqualTo(DataScope.SELF);
    }

    @Test
    void allBeatsEveryOtherActiveScope() throws Exception {
        ResolverFixture fixture = createFixture();
        seedOrganization(fixture.dataSource());
        seedUser(fixture.dataSource(), ORG_ID);
        seedRole(fixture.dataSource(), 1L, "ALL_ROLE", DataScope.ALL, 1, 0);
        seedRole(fixture.dataSource(), 2L, "CHILDREN_ROLE", DataScope.ORG_AND_CHILDREN, 1, 0);
        seedRole(fixture.dataSource(), 3L, "ORG_ROLE", DataScope.ORG_ONLY, 1, 0);
        seedRole(fixture.dataSource(), 4L, "SELF_ROLE", DataScope.SELF, 1, 0);
        assignAllRoles(fixture.dataSource());

        assertThat(fixture.resolver().resolve(USER_ID).scope()).isEqualTo(DataScope.ALL);
    }

    @Test
    void orgAndChildrenBeatsOrgOnlyAndSelf() throws Exception {
        ResolverFixture fixture = createFixture();
        seedOrganization(fixture.dataSource());
        seedUser(fixture.dataSource(), ORG_ID);
        seedRole(fixture.dataSource(), 2L, "CHILDREN_ROLE", DataScope.ORG_AND_CHILDREN, 1, 0);
        seedRole(fixture.dataSource(), 3L, "ORG_ROLE", DataScope.ORG_ONLY, 1, 0);
        seedRole(fixture.dataSource(), 4L, "SELF_ROLE", DataScope.SELF, 1, 0);
        assignAllRoles(fixture.dataSource());

        assertThat(fixture.resolver().resolve(USER_ID).scope()).isEqualTo(DataScope.ORG_AND_CHILDREN);
    }

    @Test
    void orgOnlyBeatsSelf() throws Exception {
        ResolverFixture fixture = createFixture();
        seedOrganization(fixture.dataSource());
        seedUser(fixture.dataSource(), ORG_ID);
        seedRole(fixture.dataSource(), 3L, "ORG_ROLE", DataScope.ORG_ONLY, 1, 0);
        seedRole(fixture.dataSource(), 4L, "SELF_ROLE", DataScope.SELF, 1, 0);
        assignAllRoles(fixture.dataSource());

        assertThat(fixture.resolver().resolve(USER_ID).scope()).isEqualTo(DataScope.ORG_ONLY);
    }

    @Test
    void disabledAndDeletedRolesAreIgnored() throws Exception {
        ResolverFixture fixture = createFixture();
        seedOrganization(fixture.dataSource());
        seedUser(fixture.dataSource(), ORG_ID);
        seedRole(fixture.dataSource(), 1L, "ALL_ROLE", DataScope.ALL, 0, 0);
        seedRole(fixture.dataSource(), 2L, "CHILDREN_ROLE", DataScope.ORG_AND_CHILDREN, 1, 1);
        seedRole(fixture.dataSource(), 3L, "ORG_ROLE", DataScope.ORG_ONLY, 1, 0);
        assignAllRoles(fixture.dataSource());

        assertThat(fixture.resolver().resolve(USER_ID).scope()).isEqualTo(DataScope.ORG_ONLY);
    }

    @Test
    void noActiveRolesDefaultsToSelf() throws Exception {
        ResolverFixture fixture = createFixture();
        seedUser(fixture.dataSource(), ORG_ID);

        assertThat(fixture.resolver().resolve(USER_ID).scope()).isEqualTo(DataScope.SELF);
    }

    @Test
    void missingOrganizationWithOrgAndChildrenScopeThrowsValidationError() throws Exception {
        ResolverFixture fixture = createFixture();
        seedUser(fixture.dataSource(), null);
        seedRole(fixture.dataSource(), 2L, "CHILDREN_ROLE", DataScope.ORG_AND_CHILDREN, 1, 0);
        assignRole(fixture.dataSource(), 2L);

        assertThatThrownBy(() -> fixture.resolver().resolve(USER_ID))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getErrorCode()).isEqualTo(StandardErrorCode.COMMON_VALIDATION_ERROR);
                    assertThat(exception.getErrorCode().getCode()).isEqualTo("COMMON_0002");
                    assertThat(exception.getStatus()).isEqualTo(400);
                    assertThat(exception.getMessage()).isEqualTo("Current user has no organization");
                });
    }

    @Test
    void missingOrganizationWithOrgOnlyScopeThrowsValidationError() throws Exception {
        ResolverFixture fixture = createFixture();
        seedUser(fixture.dataSource(), null);
        seedRole(fixture.dataSource(), 3L, "ORG_ROLE", DataScope.ORG_ONLY, 1, 0);
        assignRole(fixture.dataSource(), 3L);

        assertThatThrownBy(() -> fixture.resolver().resolve(USER_ID))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getErrorCode()).isEqualTo(StandardErrorCode.COMMON_VALIDATION_ERROR);
                    assertThat(exception.getErrorCode().getCode()).isEqualTo("COMMON_0002");
                    assertThat(exception.getStatus()).isEqualTo(400);
                    assertThat(exception.getMessage()).isEqualTo("Current user has no organization");
                });
    }

    @Test
    void missingOrganizationWithSelfSucceeds() throws Exception {
        ResolverFixture fixture = createFixture();
        seedUser(fixture.dataSource(), null);

        assertThat(fixture.resolver().resolve(USER_ID))
                .isEqualTo(new DataScopeContext(USER_ID, null, null, DataScope.SELF));
    }

    @Test
    void selfWithOrganizationIncludesOrganizationContext() throws Exception {
        ResolverFixture fixture = createFixture();
        seedOrganization(fixture.dataSource());
        seedUser(fixture.dataSource(), ORG_ID);

        assertThat(fixture.resolver().resolve(USER_ID))
                .isEqualTo(new DataScopeContext(
                        USER_ID,
                        ORG_ID,
                        "/200/300/",
                        DataScope.SELF
                ));
    }

    @Test
    void missingOrganizationWithAllSucceeds() throws Exception {
        ResolverFixture fixture = createFixture();
        seedUser(fixture.dataSource(), null);
        seedRole(fixture.dataSource(), 1L, "ALL_ROLE", DataScope.ALL, 1, 0);
        assignRole(fixture.dataSource(), 1L);

        assertThat(fixture.resolver().resolve(USER_ID))
                .isEqualTo(new DataScopeContext(USER_ID, null, null, DataScope.ALL));
    }

    @Test
    void contextIncludesUserOrganizationPathAndScope() throws Exception {
        ResolverFixture fixture = createFixture();
        seedOrganization(fixture.dataSource());
        seedUser(fixture.dataSource(), ORG_ID);
        seedRole(fixture.dataSource(), 2L, "CHILDREN_ROLE", DataScope.ORG_AND_CHILDREN, 1, 0);
        assignRole(fixture.dataSource(), 2L);

        assertThat(fixture.resolver().resolve(USER_ID))
                .isEqualTo(new DataScopeContext(
                        USER_ID,
                        ORG_ID,
                        "/200/300/",
                        DataScope.ORG_AND_CHILDREN
                ));
    }

    private ResolverFixture createFixture() throws Exception {
        JdbcDataSource dataSource = new JdbcDataSource();
        dataSource.setURL("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1");
        createSchema(dataSource);
        MybatisSqlSessionFactoryBean factoryBean = new MybatisSqlSessionFactoryBean();
        factoryBean.setDataSource(dataSource);
        SqlSessionFactory factory = factoryBean.getObject();
        factory.getConfiguration().addMapper(SysRoleMapper.class);
        factory.getConfiguration().addMapper(SysOrgMapper.class);
        SysRoleMapper roleMapper = new SqlSessionTemplate(factory).getMapper(SysRoleMapper.class);
        SysOrgMapper orgMapper = new SqlSessionTemplate(factory).getMapper(SysOrgMapper.class);
        DataScopeResolver resolver = new DataScopeResolver(roleMapper, orgMapper);
        return new ResolverFixture(dataSource, resolver);
    }

    private void createSchema(DataSource dataSource) throws Exception {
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
                      deleted TINYINT NOT NULL DEFAULT 0
                    )
                    """);
            statement.execute("""
                    CREATE TABLE sys_org (
                      id BIGINT NOT NULL PRIMARY KEY,
                      parent_id BIGINT NULL,
                      name VARCHAR(128) NOT NULL,
                      path VARCHAR(512) NOT NULL,
                      sort INT NOT NULL DEFAULT 0,
                      created_by BIGINT NULL,
                      created_at TIMESTAMP NULL,
                      updated_by BIGINT NULL,
                      updated_at TIMESTAMP NULL,
                      status TINYINT NOT NULL DEFAULT 1,
                      remark VARCHAR(500) NULL,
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
                      created_at TIMESTAMP NULL,
                      updated_by BIGINT NULL,
                      updated_at TIMESTAMP NULL,
                      status TINYINT NOT NULL DEFAULT 1,
                      remark VARCHAR(500) NULL,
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
    }

    private void seedOrganization(DataSource dataSource) throws Exception {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement insert = connection.prepareStatement(
                        "INSERT INTO sys_org(id, parent_id, name, path, sort, status, deleted) "
                                + "VALUES (?, NULL, ?, ?, 0, 1, 0)")) {
            insert.setLong(1, ORG_ID);
            insert.setString(2, "Headquarters");
            insert.setString(3, "/200/300/");
            assertThat(insert.executeUpdate()).isEqualTo(1);
        }
    }

    private void seedUser(DataSource dataSource, Long orgId) throws Exception {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement insert = connection.prepareStatement(
                        "INSERT INTO sys_user(id, username, password_hash, nickname, org_id, status, deleted) "
                                + "VALUES (?, ?, ?, ?, ?, 1, 0)")) {
            insert.setLong(1, USER_ID);
            insert.setString(2, "scoped-user");
            insert.setString(3, "hash");
            insert.setString(4, "Scoped User");
            if (orgId == null) {
                insert.setNull(5, java.sql.Types.BIGINT);
            } else {
                insert.setLong(5, orgId);
            }
            assertThat(insert.executeUpdate()).isEqualTo(1);
        }
    }

    private void seedRole(
            DataSource dataSource,
            Long id,
            String code,
            DataScope scope,
            int status,
            int deleted
    ) throws Exception {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement insert = connection.prepareStatement(
                        "INSERT INTO sys_role(id, name, code, status, data_scope, deleted) "
                                + "VALUES (?, ?, ?, ?, ?, ?)")) {
            insert.setLong(1, id);
            insert.setString(2, code + " Name");
            insert.setString(3, code);
            insert.setInt(4, status);
            insert.setInt(5, scope.getCode());
            insert.setInt(6, deleted);
            assertThat(insert.executeUpdate()).isEqualTo(1);
        }
    }

    private void assignAllRoles(DataSource dataSource) throws Exception {
        for (long roleId = 1; roleId <= 4; roleId++) {
            assignRole(dataSource, roleId);
        }
    }

    private void assignRole(DataSource dataSource, Long roleId) throws Exception {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement insert = connection.prepareStatement(
                        "INSERT INTO sys_user_role(id, user_id, role_id) VALUES (?, ?, ?)")) {
            insert.setLong(1, roleId * 1000);
            insert.setLong(2, USER_ID);
            insert.setLong(3, roleId);
            assertThat(insert.executeUpdate()).isEqualTo(1);
        }
    }

    private record ResolverFixture(DataSource dataSource, DataScopeResolver resolver) {
    }
}
