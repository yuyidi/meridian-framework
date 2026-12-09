package com.meridian.modules.system.shared.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import com.baomidou.mybatisplus.spring.MybatisSqlSessionFactoryBean;
import com.meridian.modules.system.shared.entity.SysOrgEntity;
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

class SysOrgMapperH2IntegrationTest {

    @Test
    void organizationTreeScopesReturnExactRows() throws Exception {
        MapperFixture fixture = createFixture();
        insertOrg(fixture, 2L, null, "/root/", 1, 0);
        insertOrg(fixture, 3L, 2L, "/root/3/", 2, 0);
        insertOrg(fixture, 9L, null, "/outside/", 3, 0);
        insertOrg(fixture, 10L, 9L, "/outside/10/", 4, 0);
        insertOrg(fixture, 11L, 2L, "/root/11/", 5, 1);

        assertThat(organizationIds(fixture, DataScope.ALL)).containsExactly(2L, 3L, 9L, 10L);
        assertThat(organizationIds(fixture, DataScope.ORG_AND_CHILDREN)).containsExactly(2L, 3L);
        assertThat(organizationIds(fixture, DataScope.ORG_ONLY)).containsExactly(2L);
        assertThat(organizationIds(fixture, DataScope.SELF)).containsExactly(2L);
    }

    @ParameterizedTest(name = "[{index}] {0}")
    @MethodSource("escapeBoundaryCases")
    void organizationScopeTreatsEachPathWildcardAsLiteral(
            String escapedCharacter,
            String rootPath,
            String descendantPath,
            String siblingPath
    ) throws Exception {
        MapperFixture fixture = createFixture();
        insertOrg(fixture, 2L, null, rootPath, 1, 0);
        insertOrg(fixture, 3L, 2L, descendantPath, 2, 0);
        insertOrg(fixture, 9L, null, siblingPath, 3, 0);

        assertThat(organizationIds(fixture, DataScope.ORG_AND_CHILDREN, rootPath))
                .as("%s must be literal", escapedCharacter)
                .containsExactly(2L, 3L);
    }

    private static Stream<Arguments> escapeBoundaryCases() {
        return Stream.of(
                Arguments.of("%", "/r%t", "/r%t/3", "/rxt"),
                Arguments.of("_", "/r_t", "/r_t/3", "/rxt"),
                Arguments.of("|", "/r|", "/r|3", "/r%")
        );
    }

    private List<Long> organizationIds(MapperFixture fixture, DataScope scope) {
        return organizationIds(fixture, scope, "/root/");
    }

    private List<Long> organizationIds(MapperFixture fixture, DataScope scope, String organizationPath) {
        return fixture.orgMapper()
                .selectAllInScope(new DataScopeContext(50L, 2L, organizationPath, scope))
                .stream()
                .map(SysOrgEntity::getId)
                .toList();
    }

    private void insertOrg(
            MapperFixture fixture,
            Long id,
            Long parentId,
            String path,
            Integer sort,
            Integer deleted
    ) throws Exception {
        try (Connection connection = fixture.dataSource().getConnection();
                PreparedStatement statement = connection.prepareStatement("""
                        INSERT INTO sys_org(id, parent_id, name, path, sort, status, deleted)
                        VALUES (?, ?, ?, ?, ?, 1, ?)
                        """)) {
            statement.setLong(1, id);
            if (parentId == null) {
                statement.setNull(2, java.sql.Types.BIGINT);
            } else {
                statement.setLong(2, parentId);
            }
            statement.setString(3, "Org " + id);
            statement.setString(4, path);
            statement.setInt(5, sort);
            statement.setInt(6, deleted);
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
        }
        MybatisSqlSessionFactoryBean factoryBean = new MybatisSqlSessionFactoryBean();
        factoryBean.setDataSource(dataSource);
        SqlSessionFactory factory = factoryBean.getObject();
        factory.getConfiguration().addMapper(SysOrgMapper.class);
        SqlSessionTemplate template = new SqlSessionTemplate(factory);
        return new MapperFixture(dataSource, template.getMapper(SysOrgMapper.class));
    }

    private record MapperFixture(
            DataSource dataSource,
            SysOrgMapper orgMapper
    ) {
    }
}
