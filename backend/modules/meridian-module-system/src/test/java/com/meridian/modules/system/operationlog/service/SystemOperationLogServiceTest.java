package com.meridian.modules.system.operationlog.service;
import com.meridian.modules.system.datascope.service.DataScopeResolver;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.baomidou.mybatisplus.spring.MybatisSqlSessionFactoryBean;
import com.meridian.modules.system.operationlog.dto.OperationLogPageRequest;
import com.meridian.modules.system.operationlog.dto.OperationLogResponse;
import com.meridian.modules.system.operationlog.mapper.SysOperationLogMapper;
import com.meridian.modules.system.shared.model.DataScope;
import com.meridian.modules.system.shared.model.DataScopeContext;
import com.meridian.modules.system.operationlog.web.OperationLogController;
import com.meridian.platform.core.error.StandardErrorCode;
import com.meridian.platform.core.exception.BusinessException;
import com.meridian.platform.core.result.PageResult;
import com.meridian.platform.core.result.Result;
import org.springframework.security.access.prepost.PreAuthorize;
import com.meridian.platform.security.user.CurrentPrincipal;
import com.meridian.platform.security.user.MeridianAuthenticationToken;
import java.lang.reflect.Method;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import javax.sql.DataSource;
import org.apache.ibatis.session.SqlSessionFactory;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mybatis.spring.SqlSessionTemplate;
import org.mockito.Mockito;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

class SystemOperationLogServiceTest {
    private static final LocalDateTime OPERATION_AT = LocalDateTime.of(2026, 11, 24, 10, 0, 0);
    private static final LocalDateTime RANGE_START = LocalDateTime.of(2026, 11, 1, 0, 0);
    private static final LocalDateTime RANGE_END = LocalDateTime.of(2026, 11, 30, 23, 59, 59);
    private static final Long CURRENT_USER_ID = 50L;
    private static final Long ROOT_ORG_ID = 10L;
    private static final Long CHILD_ORG_ID = 11L;
    private static final String ROOT_ORG_PATH = "/root/";

    private DataSource dataSource;
    private DataScopeResolver dataScopeResolver;
    private SystemOperationLogService service;

    @BeforeEach
    void setUp() throws Exception {
        JdbcDataSource h2DataSource = new JdbcDataSource();
        h2DataSource.setURL("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1");
        dataSource = h2DataSource;
        createOperationLogTable();
        createUserAndOrganizationTables();
        MybatisSqlSessionFactoryBean factoryBean = new MybatisSqlSessionFactoryBean();
        factoryBean.setDataSource(dataSource);
        SqlSessionFactory factory = factoryBean.getObject();
        factory.getConfiguration().setMapUnderscoreToCamelCase(true);
        factory.getConfiguration().addMapper(SysOperationLogMapper.class);
        SqlSessionTemplate template = new SqlSessionTemplate(factory);
        dataScopeResolver = Mockito.mock(DataScopeResolver.class);
        currentUser(CURRENT_USER_ID);
        whenResolverReturns(DataScope.ALL);
        service = new SystemOperationLogService(
                template.getMapper(SysOperationLogMapper.class),
                dataScopeResolver
        );
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void allScopeReturnsAllOperationLogsIncludingNullUserIdRows() {
        seedScopedOperationFixture();
        whenResolverReturns(DataScope.ALL);

        PageResult<OperationLogResponse> result = service.pageOperationLogs(pageRequest());

        assertThat(result.getTotal()).isEqualTo(5);
        assertThat(result.getRecords())
                .extracting(OperationLogResponse::id)
                .containsExactly("900", "53", "52", "51", "50");
    }

    @Test
    void selfScopeReturnsOnlyCurrentUsersOperationLogs() {
        seedScopedOperationFixture();
        whenResolverReturns(DataScope.SELF);

        PageResult<OperationLogResponse> result = service.pageOperationLogs(pageRequest());

        assertThat(result.getTotal()).isEqualTo(1);
        assertThat(result.getRecords())
                .extracting(OperationLogResponse::id)
                .containsExactly("50");
        assertThat(result.getRecords().get(0).userId()).isEqualTo("50");
    }

    @Test
    void orgOnlyScopeReturnsOnlyLogsForUsersInCurrentOrganization() {
        seedScopedOperationFixture();
        whenResolverReturns(DataScope.ORG_ONLY);

        PageResult<OperationLogResponse> result = service.pageOperationLogs(pageRequest());

        assertThat(result.getTotal()).isEqualTo(2);
        assertThat(result.getRecords())
                .extracting(OperationLogResponse::id)
                .containsExactly("51", "50");
    }

    @Test
    void orgAndChildrenScopeReturnsLogsForCurrentAndDescendantOrganizations() {
        seedScopedOperationFixture();
        whenResolverReturns(DataScope.ORG_AND_CHILDREN);

        PageResult<OperationLogResponse> result = service.pageOperationLogs(pageRequest());

        assertThat(result.getTotal()).isEqualTo(3);
        assertThat(result.getRecords())
                .extracting(OperationLogResponse::id)
                .containsExactly("52", "51", "50");
    }

    @ParameterizedTest(name = "[{index}] {0}")
    @MethodSource("escapeBoundaryCases")
    void orgAndChildrenScopeTreatsEachPathWildcardAsLiteral(
            String escapedCharacter,
            String rootPath,
            String descendantPath,
            String siblingPath
    ) {
        seedScopedOperationFixture(rootPath, descendantPath, siblingPath);
        whenResolverReturns(DataScope.ORG_AND_CHILDREN, rootPath);

        PageResult<OperationLogResponse> result = service.pageOperationLogs(pageRequest());

        assertThat(result.getTotal()).as("%s must be literal", escapedCharacter).isEqualTo(3);
        assertThat(result.getRecords())
                .as("%s must be literal", escapedCharacter)
                .extracting(OperationLogResponse::id)
                .containsExactly("52", "51", "50");
    }

    private static Stream<Arguments> escapeBoundaryCases() {
        return Stream.of(
                Arguments.of("%", "/r%t", "/r%t/3", "/rxt"),
                Arguments.of("_", "/r_t", "/r_t/3", "/rxt"),
                Arguments.of("|", "/r|", "/r|3", "/r%")
        );
    }

    @Test
    void nullUserIdRowsAreVisibleOnlyToAllScope() {
        seedScopedOperationFixture();

        for (DataScope scope : List.of(
                DataScope.ORG_AND_CHILDREN,
                DataScope.ORG_ONLY,
                DataScope.SELF
        )) {
            whenResolverReturns(scope);
            PageResult<OperationLogResponse> result = service.pageOperationLogs(pageRequest());

            assertThat(result.getRecords())
                    .extracting(OperationLogResponse::id)
                    .as("scope %s must exclude null user_id rows", scope)
                    .doesNotContain("900");
        }

        whenResolverReturns(DataScope.ALL);
        assertThat(service.pageOperationLogs(pageRequest()).getRecords())
                .extracting(OperationLogResponse::id)
                .contains("900");
    }

    @Test
    void keywordFilterRemainsCompatibleWithScopedOperationLogs() {
        seedScopedOperationFixture();
        whenResolverReturns(DataScope.SELF);

        PageResult<OperationLogResponse> result = service.pageOperationLogs(request("current"));

        assertThat(result.getTotal()).isEqualTo(1);
        assertThat(result.getRecords())
                .extracting(OperationLogResponse::id)
                .containsExactly("50");
    }

    @Test
    void pageMapsIdsAndDatesCorrectly() {
        insertOperation(
                101L,
                "trace-1",
                55L,
                "admin",
                "用户管理",
                "创建用户",
                "POST",
                "/api/system/users",
                "{\"username\":\"new.user\"}",
                "0",
                null,
                42L,
                "127.0.0.1",
                "Mozilla/5.0",
                OPERATION_AT
        );

        PageResult<OperationLogResponse> result = service.pageOperationLogs(
                new OperationLogPageRequest(null, null, null, null, null, null, 1L, 20L));

        assertThat(result.getPage()).isEqualTo(1);
        assertThat(result.getSize()).isEqualTo(20);
        assertThat(result.getTotal()).isEqualTo(1);
        assertThat(result.getRecords()).containsExactly(new OperationLogResponse(
                "101",
                "trace-1",
                "55",
                "admin",
                "用户管理",
                "创建用户",
                "POST",
                "/api/system/users",
                "{\"username\":\"new.user\"}",
                "0",
                null,
                42L,
                "127.0.0.1",
                "Mozilla/5.0",
                "2026-11-24T10:00"
        ));
    }

    @Test
    void keywordFiltersUsernameModuleActionPathAndTraceId() {
        insertOperation(1L, "trace-user", 1L, "admin", "用户管理", "创建用户", "POST", "/api/system/users", null, "0", null, 1L, "127.0.0.1", "agent", OPERATION_AT);
        insertOperation(2L, "trace-role", 2L, "bob", "角色管理", "创建角色", "POST", "/api/system/roles", null, "0", null, 2L, "127.0.0.1", "agent", OPERATION_AT.plusMinutes(1));

        assertThat(service.pageOperationLogs(request("admin")).getRecords())
                .extracting(OperationLogResponse::id)
                .containsExactly("1");
        assertThat(service.pageOperationLogs(request("用户管理")).getRecords())
                .extracting(OperationLogResponse::id)
                .containsExactly("1");
        assertThat(service.pageOperationLogs(request("创建角色")).getRecords())
                .extracting(OperationLogResponse::id)
                .containsExactly("2");
        assertThat(service.pageOperationLogs(request("/api/system/roles")).getRecords())
                .extracting(OperationLogResponse::id)
                .containsExactly("2");
        assertThat(service.pageOperationLogs(request("trace-role")).getRecords())
                .extracting(OperationLogResponse::id)
                .containsExactly("2");
    }

    @Test
    void moduleAndActionFiltersWork() {
        insertOperation(1L, "trace-1", 1L, "admin", "用户管理", "创建用户", "POST", "/api/system/users", null, "0", null, 1L, "127.0.0.1", "agent", OPERATION_AT);
        insertOperation(2L, "trace-2", 1L, "admin", "用户管理", "删除用户", "DELETE", "/api/system/users/1", null, "0", null, 2L, "127.0.0.1", "agent", OPERATION_AT.plusMinutes(1));

        PageResult<OperationLogResponse> byModule = service.pageOperationLogs(
                new OperationLogPageRequest(null, "用户管理", null, null, null, null, 1L, 20L));
        PageResult<OperationLogResponse> byAction = service.pageOperationLogs(
                new OperationLogPageRequest(null, null, "删除用户", null, null, null, 1L, 20L));

        assertThat(byModule.getTotal()).isEqualTo(2);
        assertThat(byAction.getRecords()).extracting(OperationLogResponse::id).containsExactly("2");
    }

    @Test
    void dateRangeIsInclusive() {
        insertOperation(1L, "before", null, null, "系统配置", "更新配置", "PUT", "/api/system/configs", null, "0", null, 1L, "127.0.0.1", "agent", RANGE_START.minusSeconds(1));
        insertOperation(2L, "start", null, null, "系统配置", "更新配置", "PUT", "/api/system/configs", null, "0", null, 1L, "127.0.0.1", "agent", RANGE_START);
        insertOperation(3L, "after", null, null, "系统配置", "更新配置", "PUT", "/api/system/configs", null, "0", null, 1L, "127.0.0.1", "agent", RANGE_END.plusSeconds(1));
        insertOperation(4L, "end", null, null, "系统配置", "更新配置", "PUT", "/api/system/configs", null, "0", null, 1L, "127.0.0.1", "agent", RANGE_END);

        PageResult<OperationLogResponse> result = service.pageOperationLogs(
                new OperationLogPageRequest(null, null, null, null, RANGE_START, RANGE_END, 1L, 20L));

        assertThat(result.getRecords()).extracting(OperationLogResponse::id).containsExactly("4", "2");
    }

    @Test
    void invalidDateOrderIsRejected() {
        assertThatThrownBy(() -> service.pageOperationLogs(
                new OperationLogPageRequest(null, null, null, null, RANGE_END, RANGE_START, 1L, 20L)))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getErrorCode()).isEqualTo(StandardErrorCode.COMMON_VALIDATION_ERROR);
                    assertThat(exception.getMessage()).isEqualTo("startTime must not be later than endTime");
                });
    }

    @Test
    void pageSizeIsCappedAt200() {
        for (long id = 1; id <= 201; id++) {
            insertOperation(
                    id,
                    "trace-" + id,
                    id,
                    "user-" + id,
                    "用户管理",
                    "创建用户",
                    "POST",
                    "/api/system/users",
                    null,
                    "0",
                    null,
                    id,
                    "127.0.0.1",
                    "Agent",
                    OPERATION_AT.plusNanos(id)
            );
        }

        PageResult<OperationLogResponse> result = service.pageOperationLogs(
                new OperationLogPageRequest(null, null, null, null, null, null, 1L, 500L));

        assertThat(result.getSize()).isEqualTo(200);
        assertThat(result.getTotal()).isEqualTo(201);
        assertThat(result.getRecords()).hasSize(200);
        assertThat(result.getRecords().get(0).id()).isEqualTo("201");
        assertThat(result.getRecords().get(199).id()).isEqualTo("2");
    }

    @Test
    void pageIsReadOnlyAndDoesNotMutateOperationLogData() throws Exception {
        insertOperation(101L, "trace-1", 1L, "admin", "系统配置", "更新配置", "PUT", "/api/system/configs", "{}", "0", null, 10L, "127.0.0.1", "agent", OPERATION_AT);
        List<String> before = allOperationRows();

        service.pageOperationLogs(new OperationLogPageRequest(null, null, null, null, null, null, 1L, 20L));

        assertThat(allOperationRows()).isEqualTo(before);
    }

    @Test
    void controllerExposesOperationLogPageWithPermissionAndSuccessContract() throws Exception {
        OperationLogController controller = new OperationLogController(service);

        Result<PageResult<OperationLogResponse>> result = controller.page(
                new OperationLogPageRequest(null, null, null, null, null, null, 1L, 20L));

        assertThat(result.getCode()).isEqualTo(0);
        assertThat(result.getData().getRecords()).isEmpty();
        assertThat(result.getData().getTotal()).isZero();
        assertThat(controller.getClass().getAnnotation(RestController.class)).isNotNull();
        assertThat(controller.getClass().getAnnotation(RequestMapping.class).value())
                .containsExactly("/api/system");
        Method page = OperationLogController.class.getMethod("page", OperationLogPageRequest.class);
        assertThat(page.getAnnotation(GetMapping.class).value()).containsExactly("/operation-logs");
        assertThat(page.getAnnotation(PreAuthorize.class).value())
                .isEqualTo("hasAuthority('PERMISSION_system:operation-log:list')");
    }

    private OperationLogPageRequest request(String keyword) {
        return new OperationLogPageRequest(keyword, null, null, null, null, null, 1L, 20L);
    }

    private OperationLogPageRequest pageRequest() {
        return new OperationLogPageRequest(null, null, null, null, null, null, 1L, 20L);
    }

    private void createUserAndOrganizationTables() throws SQLException {
        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement()) {
            statement.execute("""
                    CREATE TABLE sys_org (
                      id BIGINT NOT NULL PRIMARY KEY,
                      path VARCHAR(255) NOT NULL
                    )
                    """);
            statement.execute("""
                    CREATE TABLE sys_user (
                      id BIGINT NOT NULL PRIMARY KEY,
                      org_id BIGINT NULL
                    )
                    """);
        }
    }

    private void seedScopedOperationFixture() {
        seedScopedOperationFixture(ROOT_ORG_PATH, ROOT_ORG_PATH + CHILD_ORG_ID + "/", "/root-other/");
    }

    private void seedScopedOperationFixture(
            String rootOrgPath,
            String childOrgPath,
            String siblingOrgPath
    ) {
        insertOrg(ROOT_ORG_ID, rootOrgPath);
        insertOrg(CHILD_ORG_ID, childOrgPath);
        insertOrg(12L, siblingOrgPath);
        insertUser(CURRENT_USER_ID, ROOT_ORG_ID);
        insertUser(51L, ROOT_ORG_ID);
        insertUser(52L, CHILD_ORG_ID);
        insertUser(53L, 12L);

        insertScopedOperation(CURRENT_USER_ID, "current", OPERATION_AT);
        insertScopedOperation(51L, "root-peer", OPERATION_AT.plusNanos(1));
        insertScopedOperation(52L, "child-user", OPERATION_AT.plusNanos(2));
        insertScopedOperation(53L, "sibling-user", OPERATION_AT.plusNanos(3));
        insertScopedOperation(null, "unknown-user", OPERATION_AT.plusNanos(4));
    }

    private void insertOrg(Long id, String path) {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement("""
                        INSERT INTO sys_org(id, path) VALUES (?, ?)
                        """)) {
            statement.setLong(1, id);
            statement.setString(2, path);
            assertThat(statement.executeUpdate()).isEqualTo(1);
        } catch (SQLException exception) {
            throw new IllegalStateException("Could not seed organization", exception);
        }
    }

    private void insertUser(Long id, Long orgId) {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement("""
                        INSERT INTO sys_user(id, org_id) VALUES (?, ?)
                        """)) {
            statement.setLong(1, id);
            statement.setLong(2, orgId);
            assertThat(statement.executeUpdate()).isEqualTo(1);
        } catch (SQLException exception) {
            throw new IllegalStateException("Could not seed user", exception);
        }
    }

    private void insertScopedOperation(Long userId, String username, LocalDateTime operationAt) {
        insertOperation(
                userId == null ? 900L : userId,
                "trace-" + (userId == null ? "unknown" : userId),
                userId,
                username,
                "用户管理",
                "查询用户",
                "GET",
                "/api/system/users",
                null,
                "0",
                null,
                1L,
                "127.0.0.1",
                "Agent " + username,
                operationAt
        );
    }

    private void whenResolverReturns(DataScope scope) {
        whenResolverReturns(scope, ROOT_ORG_PATH);
    }

    private void whenResolverReturns(DataScope scope, String rootOrgPath) {
        Mockito.when(dataScopeResolver.resolve(CURRENT_USER_ID))
                .thenReturn(new DataScopeContext(
                        CURRENT_USER_ID,
                        ROOT_ORG_ID,
                        rootOrgPath,
                        scope
                ));
    }

    private void currentUser(Long userId) {
        SecurityContextHolder.getContext().setAuthentication(new MeridianAuthenticationToken(
                new CurrentPrincipal(userId, "current"),
                List.of()
        ));
    }

    private void createOperationLogTable() throws SQLException {
        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement()) {
            statement.execute("""
                    CREATE TABLE sys_operation_log (
                      id BIGINT NOT NULL PRIMARY KEY,
                      trace_id VARCHAR(64) NULL,
                      user_id BIGINT NULL,
                      username VARCHAR(64) NULL,
                      module VARCHAR(64) NOT NULL,
                      action VARCHAR(128) NOT NULL,
                      method VARCHAR(16) NOT NULL,
                      path VARCHAR(512) NOT NULL,
                      request_params TEXT NULL,
                      response_code VARCHAR(64) NULL,
                      error_message VARCHAR(1000) NULL,
                      cost_ms BIGINT NOT NULL,
                      ip VARCHAR(64) NULL,
                      user_agent VARCHAR(512) NULL,
                      operation_at TIMESTAMP(6) NOT NULL
                    )
                    """);
        }
    }

    private void insertOperation(
            Long id,
            String traceId,
            Long userId,
            String username,
            String module,
            String action,
            String method,
            String path,
            String requestParams,
            String responseCode,
            String errorMessage,
            Long costMs,
            String ip,
            String userAgent,
            LocalDateTime operationAt
    ) {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement("""
                        INSERT INTO sys_operation_log(
                          id, trace_id, user_id, username, module, action, method, path,
                          request_params, response_code, error_message, cost_ms, ip, user_agent, operation_at
                        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """)) {
            statement.setLong(1, id);
            statement.setString(2, traceId);
            setNullableLong(statement, 3, userId);
            statement.setString(4, username);
            statement.setString(5, module);
            statement.setString(6, action);
            statement.setString(7, method);
            statement.setString(8, path);
            statement.setString(9, requestParams);
            statement.setString(10, responseCode);
            statement.setString(11, errorMessage);
            statement.setLong(12, costMs);
            statement.setString(13, ip);
            statement.setString(14, userAgent);
            statement.setObject(15, operationAt);
            assertThat(statement.executeUpdate()).isEqualTo(1);
        } catch (SQLException exception) {
            throw new IllegalStateException("Could not seed operation log", exception);
        }
    }

    private void setNullableLong(PreparedStatement statement, int index, Long value) throws SQLException {
        if (value == null) {
            statement.setNull(index, java.sql.Types.BIGINT);
        } else {
            statement.setLong(index, value);
        }
    }

    private List<String> allOperationRows() throws SQLException {
        List<String> rows = new ArrayList<>();
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(
                        "SELECT * FROM sys_operation_log ORDER BY id");
                ResultSet result = statement.executeQuery()) {
            while (result.next()) {
                rows.add(String.join(
                        "|",
                        String.valueOf(result.getLong("id")),
                        String.valueOf(result.getString("trace_id")),
                        String.valueOf(result.getObject("user_id", Long.class)),
                        String.valueOf(result.getString("username")),
                        String.valueOf(result.getString("module")),
                        String.valueOf(result.getString("action")),
                        String.valueOf(result.getString("method")),
                        String.valueOf(result.getString("path")),
                        String.valueOf(result.getString("request_params")),
                        String.valueOf(result.getString("response_code")),
                        String.valueOf(result.getString("error_message")),
                        String.valueOf(result.getLong("cost_ms")),
                        String.valueOf(result.getString("ip")),
                        String.valueOf(result.getString("user_agent")),
                        result.getObject("operation_at", LocalDateTime.class).toString()
                ));
            }
        }
        return rows;
    }
}
