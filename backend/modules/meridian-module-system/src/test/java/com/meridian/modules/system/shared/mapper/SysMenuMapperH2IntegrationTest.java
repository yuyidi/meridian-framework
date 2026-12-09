package com.meridian.modules.system.shared.mapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.baomidou.mybatisplus.spring.MybatisSqlSessionFactoryBean;
import com.meridian.modules.system.shared.entity.SysMenuEntity;
import com.meridian.modules.system.menu.service.SystemMenuAdminService;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.List;
import java.util.UUID;
import javax.sql.DataSource;
import org.apache.ibatis.session.SqlSessionFactory;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

class SysMenuMapperH2IntegrationTest {

    @Test
    void duplicateCountsIncludeRowsWhenExcludingIdIsNull() throws Exception {
        MapperFixture fixture = createFixture();
        SysMenuMapper mapper = fixture.mapper();
        mapper.insert(menu(10L, "/old", "old/index", "system:old"));

        assertThat(mapper.countDuplicateRoutePath("/old", null)).isEqualTo(1);
        assertThat(mapper.countDuplicatePermission("system:old", null)).isEqualTo(1);
    }

    @Test
    void existingMenuTraversalIncludesDisabledIntermediateMenus() throws Exception {
        MapperFixture fixture = createFixture();
        SysMenuMapper mapper = fixture.mapper();
        SysMenuEntity parent = menu(10L, "/parent", "parent/index", null);
        SysMenuEntity disabled = menu(11L, "/disabled", "disabled/index", null);
        disabled.setParentId(10L);
        disabled.setStatus(0);
        SysMenuEntity grandchild = menu(12L, "/grandchild", "grandchild/index", null);
        grandchild.setParentId(11L);
        mapper.insert(parent);
        mapper.insert(disabled);
        mapper.insert(grandchild);

        List<Long> menuIds = mapper.selectExistingMenus().stream()
                .map(SysMenuEntity::getId)
                .toList();

        assertThat(menuIds).containsExactly(10L, 11L, 12L);
    }

    @Test
    void logicalDeleteClearsUniqueValuesAndAllowsReuse() throws Exception {
        MapperFixture fixture = createFixture();
        SysMenuMapper mapper = fixture.mapper();
        SysMenuEntity original = menu(10L, "/old", "old/index", "system:old");
        mapper.insert(original);
        DataSourceTransactionManager transactionManager = new DataSourceTransactionManager(fixture.dataSource());
        SystemMenuAdminService service = new SystemMenuAdminService(
                mapper,
                new TransactionTemplate(transactionManager)
        );

        service.delete(10L);

        assertThat(mapper.selectById(10L)).isNull();
        try (Connection connection = fixture.dataSource().getConnection();
                PreparedStatement query = connection.prepareStatement(
                        "SELECT deleted, route_path, component_key, permission FROM sys_menu WHERE id = 10");
                ResultSet result = query.executeQuery()) {
            assertThat(result.next()).isTrue();
            assertThat(result.getInt("deleted")).isEqualTo(1);
            assertThat(result.getString("route_path")).isNull();
            assertThat(result.getString("component_key")).isEqualTo("old/index");
            assertThat(result.getString("permission")).isNull();
        }

        SysMenuEntity reused = menu(20L, "/old", "reused/index", "system:old");
        mapper.insert(reused);
        assertThat(mapper.countDuplicateRoutePath("/old", null)).isEqualTo(1);
        assertThat(mapper.countDuplicatePermission("system:old", null)).isEqualTo(1);
        assertThat(mapper.selectById(20L)).isNotNull();
    }

    @Test
    void partialDeleteFailureLeavesLiveMenuUnchanged() throws Exception {
        MapperFixture fixture = createFixture();
        SysMenuMapper transactionalMapper = new SqlSessionTemplate(fixture.sqlSessionFactory())
                .getMapper(SysMenuMapper.class);
        SysMenuMapper failingMapper = (SysMenuMapper) Proxy.newProxyInstance(
                SysMenuMapper.class.getClassLoader(),
                new Class<?>[] {SysMenuMapper.class},
                (InvocationHandler) (proxy, method, args) -> {
                    if ("deleteById".equals(method.getName())) {
                        throw new IllegalStateException("logical delete failed");
                    }
                    return method.invoke(transactionalMapper, args);
                });
        DataSourceTransactionManager transactionManager = new DataSourceTransactionManager(fixture.dataSource());
        SystemMenuAdminService service = new SystemMenuAdminService(
                failingMapper,
                new TransactionTemplate(transactionManager)
        );
        SysMenuEntity original = menu(10L, "/old", "old/index", "system:old");
        mapperInsert(transactionalMapper, original);

        assertThatThrownBy(() -> service.delete(10L))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("logical delete failed");

        try (Connection connection = fixture.dataSource().getConnection();
                PreparedStatement query = connection.prepareStatement(
                        "SELECT deleted, route_path, component_key, permission FROM sys_menu WHERE id = 10");
                ResultSet result = query.executeQuery()) {
            assertThat(result.next()).isTrue();
            assertThat(result.getInt("deleted")).isZero();
            assertThat(result.getString("route_path")).isEqualTo("/old");
            assertThat(result.getString("component_key")).isEqualTo("old/index");
            assertThat(result.getString("permission")).isEqualTo("system:old");
        }
    }

    private static void mapperInsert(SysMenuMapper mapper, SysMenuEntity menu) {
        assertThat(mapper.insert(menu)).isEqualTo(1);
    }

    private MapperFixture createFixture() throws Exception {
        JdbcDataSource dataSource = new JdbcDataSource();
        dataSource.setURL("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1");
        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement()) {
            statement.execute("""
                    CREATE TABLE sys_menu (
                      id BIGINT NOT NULL PRIMARY KEY,
                      parent_id BIGINT NULL,
                      name VARCHAR(64) NOT NULL,
                      type TINYINT NOT NULL,
                      route_path VARCHAR(255) NULL,
                      component_key VARCHAR(255) NULL,
                      permission VARCHAR(128) NULL,
                      icon VARCHAR(64) NULL,
                      sort INT NOT NULL DEFAULT 0,
                      visible TINYINT NOT NULL DEFAULT 1,
                      created_by BIGINT NULL,
                      created_at TIMESTAMP NULL,
                      updated_by BIGINT NULL,
                      updated_at TIMESTAMP NULL,
                      status TINYINT NOT NULL DEFAULT 1,
                      remark VARCHAR(255) NULL,
                      deleted TINYINT NOT NULL DEFAULT 0,
                      CONSTRAINT uk_sys_menu_route UNIQUE(route_path),
                      CONSTRAINT uk_sys_menu_permission UNIQUE(permission)
                    )
                    """);
            statement.execute("""
                    CREATE TABLE sys_role_menu (
                      id BIGINT NOT NULL PRIMARY KEY,
                      role_id BIGINT NOT NULL,
                      menu_id BIGINT NOT NULL
                    )
                    """);
        }
        MybatisSqlSessionFactoryBean factoryBean = new MybatisSqlSessionFactoryBean();
        factoryBean.setDataSource(dataSource);
        SqlSessionFactory factory = factoryBean.getObject();
        factory.getConfiguration().addMapper(SysMenuMapper.class);
        SysMenuMapper mapper = new SqlSessionTemplate(factory).getMapper(SysMenuMapper.class);
        return new MapperFixture(mapper, dataSource, factory);
    }

    private SysMenuEntity menu(
            Long id,
            String routePath,
            String componentKey,
            String permission
    ) {
        SysMenuEntity entity = new SysMenuEntity();
        entity.setId(id);
        entity.setName("Menu " + id);
        entity.setType(routePath == null ? 1 : 2);
        entity.setRoutePath(routePath);
        entity.setComponentKey(componentKey);
        entity.setPermission(permission);
        entity.setSort(1);
        entity.setVisible(1);
        entity.setStatus(1);
        entity.setDeleted(0);
        return entity;
    }

    private record MapperFixture(
            SysMenuMapper mapper,
            DataSource dataSource,
            SqlSessionFactory sqlSessionFactory
    ) {
    }
}
