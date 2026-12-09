package com.meridian.modules.system.loginlog.service;
import com.meridian.modules.system.datascope.service.DataScopeResolver;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.baomidou.mybatisplus.spring.MybatisSqlSessionFactoryBean;
import com.meridian.modules.system.loginlog.dto.LoginLogPageRequest;
import com.meridian.modules.system.loginlog.dto.LoginLogResponse;
import com.meridian.modules.system.loginlog.mapper.SysLoginLogMapper;
import com.meridian.modules.system.shared.model.DataScope;
import com.meridian.modules.system.shared.model.DataScopeContext;
import com.meridian.modules.system.loginlog.web.LoginLogController;
import com.meridian.platform.core.error.StandardErrorCode;
import com.meridian.platform.core.exception.BusinessException;
import com.meridian.platform.core.result.PageResult;
import com.meridian.platform.core.result.Result;
import org.springframework.security.access.prepost.PreAuthorize;
import com.meridian.platform.security.user.CurrentPrincipal;
import com.meridian.platform.security.user.MeridianAuthenticationToken;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.lang.reflect.Method;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import javax.sql.DataSource;
import org.apache.ibatis.session.SqlSessionFactory;
import org.h2.jdbcx.JdbcDataSource;
import org.mybatis.spring.SqlSessionTemplate;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.Mockito;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

class SystemLoginLogServiceTest {
    private static final LocalDateTime LOGIN_AT = LocalDateTime.of(2026, 11, 24, 10, 0, 0);
    private static final LocalDateTime RANGE_START = LocalDateTime.of(2026, 11, 1, 0, 0);
    private static final LocalDateTime RANGE_END = LocalDateTime.of(2026, 11, 30, 23, 59, 59);
    private static final Long CURRENT_USER_ID = 50L;
    private static final Long ROOT_ORG_ID = 10L;
    private static final Long CHILD_ORG_ID = 11L;
    private static final Long SIBLING_ORG_ID = 12L;
    private static final Long SIBLING_USER_ID = 53L;
    private static final String ROOT_ORG_PATH = "/root/";
    private static final String SIBLING_ORG_PATH = "/root-other/";

    private DataSource dataSource;
    private DataScopeResolver dataScopeResolver;
    private SystemLoginLogService service;

    @BeforeEach
    void setUp() throws Exception {
        JdbcDataSource h2DataSource = new JdbcDataSource();
        h2DataSource.setURL("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1");
        dataSource = h2DataSource;
        createLoginLogTable();
        createUserAndOrganizationTables();
        MybatisSqlSessionFactoryBean factoryBean = new MybatisSqlSessionFactoryBean();
        factoryBean.setDataSource(dataSource);
        SqlSessionFactory factory = factoryBean.getObject();
        factory.getConfiguration().setMapUnderscoreToCamelCase(true);
        factory.getConfiguration().addMapper(SysLoginLogMapper.class);
        SqlSessionTemplate template = new SqlSessionTemplate(factory);
        dataScopeResolver = Mockito.mock(DataScopeResolver.class);
        currentUser(CURRENT_USER_ID);
        whenResolverReturns(DataScope.ALL);
        service = new SystemLoginLogService(
                template.getMapper(SysLoginLogMapper.class),
                dataScopeResolver
        );
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void pageMapsIdsToStringsAndDatesToIsoStrings() {
        insertLogin(
                101L,
                "admin",
                55L,
                "SUCCESS",
                null,
                "127.0.0.1",
                "Mozilla/5.0",
                LOGIN_AT
        );

        PageResult<LoginLogResponse> result = service.pageLoginLogs(
                new LoginLogPageRequest(null, null, null, null, 1L, 20L));

        assertThat(result.getPage()).isEqualTo(1);
        assertThat(result.getSize()).isEqualTo(20);
        assertThat(result.getTotal()).isEqualTo(1);
        assertThat(result.getRecords()).containsExactly(new LoginLogResponse(
                "101",
                "admin",
                "55",
                "SUCCESS",
                null,
                "127.0.0.1",
                "Mozilla/5.0",
                "2026-11-24T10:00"
        ));
    }

    @Test
    void allScopeReturnsAllLoginLogsIncludingUnknownUserRows() {
        seedScopedLoginFixture();
        whenResolverReturns(DataScope.ALL);

        PageResult<LoginLogResponse> result = service.pageLoginLogs(pageRequest());

        assertThat(result.getTotal()).isEqualTo(5);
        assertThat(result.getRecords())
                .extracting(LoginLogResponse::id)
                .containsExactly("900", "53", "52", "51", "50");
    }

    @Test
    void selfScopeReturnsOnlyCurrentUsersLoginLogs() {
        seedScopedLoginFixture();
        whenResolverReturns(DataScope.SELF);

        PageResult<LoginLogResponse> result = service.pageLoginLogs(pageRequest());

        assertThat(result.getTotal()).isEqualTo(1);
        assertThat(result.getRecords())
                .extracting(LoginLogResponse::id)
                .containsExactly("50");
        assertThat(result.getRecords().get(0).userId()).isEqualTo("50");
    }

    @Test
    void orgOnlyScopeReturnsOnlyLogsForUsersInCurrentOrganization() {
        seedScopedLoginFixture();
        whenResolverReturns(DataScope.ORG_ONLY);

        PageResult<LoginLogResponse> result = service.pageLoginLogs(pageRequest());

        assertThat(result.getTotal()).isEqualTo(2);
        assertThat(result.getRecords())
                .extracting(LoginLogResponse::id)
                .containsExactly("51", "50");
    }

    @Test
    void orgAndChildrenScopeReturnsCurrentAndDescendantLogsAndExcludesSiblingOrganization() {
        seedScopedLoginFixture();
        whenResolverReturns(DataScope.ORG_AND_CHILDREN);

        PageResult<LoginLogResponse> result = service.pageLoginLogs(pageRequest());

        assertThat(result.getTotal()).isEqualTo(3);
        assertThat(result.getRecords())
                .extracting(LoginLogResponse::id)
                .containsExactly("52", "51", "50")
                .doesNotContain(String.valueOf(SIBLING_USER_ID));
    }

    @ParameterizedTest(name = "[{index}] {0}")
    @MethodSource("escapeBoundaryCases")
    void orgAndChildrenScopeTreatsEachPathWildcardAsLiteral(
            String escapedCharacter,
            String rootPath,
            String descendantPath,
            String siblingPath
    ) {
        seedScopedLoginFixture(rootPath, descendantPath, siblingPath);
        whenResolverReturns(DataScope.ORG_AND_CHILDREN, rootPath);

        PageResult<LoginLogResponse> result = service.pageLoginLogs(pageRequest());

        assertThat(result.getTotal()).as("%s must be literal", escapedCharacter).isEqualTo(3);
        assertThat(result.getRecords())
                .as("%s must be literal", escapedCharacter)
                .extracting(LoginLogResponse::id)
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
    void unknownUserRowsAreVisibleOnlyToAllScope() {
        seedScopedLoginFixture();

        for (DataScope scope : List.of(
                DataScope.ORG_AND_CHILDREN,
                DataScope.ORG_ONLY,
                DataScope.SELF
        )) {
            whenResolverReturns(scope);
            PageResult<LoginLogResponse> result = service.pageLoginLogs(pageRequest());

            assertThat(result.getRecords())
                    .extracting(LoginLogResponse::id)
                    .as("scope %s must exclude null user_id rows", scope)
                    .doesNotContain("900");
        }

        whenResolverReturns(DataScope.ALL);
        assertThat(service.pageLoginLogs(pageRequest()).getRecords())
                .extracting(LoginLogResponse::id)
                .contains("900");
    }

    @Test
    void keywordFiltersUsernameOrIp() {
        insertLogin(1L, "alice", 10L, "SUCCESS", null, "10.0.0.8", "Agent A", LOGIN_AT);
        insertLogin(2L, "bob", 11L, "FAILED", "bad password", "192.168.1.8", "Agent B", LOGIN_AT.plusMinutes(1));

        PageResult<LoginLogResponse> byUsername = service.pageLoginLogs(
                new LoginLogPageRequest("  alice  ", null, null, null, 1L, 20L));
        PageResult<LoginLogResponse> byIp = service.pageLoginLogs(
                new LoginLogPageRequest("10.0", null, null, null, 1L, 20L));

        assertThat(byUsername.getRecords()).extracting(LoginLogResponse::id).containsExactly("1");
        assertThat(byIp.getRecords()).extracting(LoginLogResponse::id).containsExactly("1");
    }

    @Test
    void resultFilterAcceptsSuccessOrFailedOnly() {
        insertLogin(1L, "admin", 10L, "SUCCESS", null, "127.0.0.1", "Agent A", LOGIN_AT);
        insertLogin(2L, "admin", 10L, "FAILED", "bad password", "127.0.0.1", "Agent A", LOGIN_AT.plusMinutes(1));

        PageResult<LoginLogResponse> success = service.pageLoginLogs(
                new LoginLogPageRequest(null, "SUCCESS", null, null, 1L, 20L));
        PageResult<LoginLogResponse> failed = service.pageLoginLogs(
                new LoginLogPageRequest(null, "FAILED", null, null, 1L, 20L));

        assertThat(success.getRecords()).extracting(LoginLogResponse::loginResult).containsExactly("SUCCESS");
        assertThat(failed.getRecords()).extracting(LoginLogResponse::loginResult).containsExactly("FAILED");
        assertThatThrownBy(() -> service.pageLoginLogs(
                new LoginLogPageRequest(null, "UNKNOWN", null, null, 1L, 20L)))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getErrorCode()).isEqualTo(StandardErrorCode.COMMON_VALIDATION_ERROR);
                    assertThat(exception.getErrorCode().getCode()).isEqualTo("COMMON_0002");
                });
    }

    @Test
    void dateRangeIsInclusive() {
        insertLogin(1L, "before", null, "SUCCESS", null, "127.0.0.1", "Agent", RANGE_START.minusSeconds(1));
        insertLogin(2L, "start", null, "SUCCESS", null, "127.0.0.1", "Agent", RANGE_START);
        insertLogin(3L, "after", null, "SUCCESS", null, "127.0.0.1", "Agent", RANGE_END.plusSeconds(1));
        insertLogin(4L, "end", null, "SUCCESS", null, "127.0.0.1", "Agent", RANGE_END);

        PageResult<LoginLogResponse> result = service.pageLoginLogs(
                new LoginLogPageRequest(null, null, RANGE_START, RANGE_END, 1L, 20L));

        assertThat(result.getRecords()).extracting(LoginLogResponse::id).containsExactly("4", "2");
    }

    @Test
    void invalidDateOrderIsRejected() {
        assertThatThrownBy(() -> service.pageLoginLogs(
                new LoginLogPageRequest(null, null, RANGE_END, RANGE_START, 1L, 20L)))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getErrorCode()).isEqualTo(StandardErrorCode.COMMON_VALIDATION_ERROR);
                    assertThat(exception.getMessage()).isEqualTo("startTime must not be later than endTime");
                });
    }

    @Test
    void pageSizeIsCappedAt200() {
        for (long id = 1; id <= 201; id++) {
            insertLogin(
                    id,
                    "user-" + id,
                    id,
                    "SUCCESS",
                    null,
                    "127.0.0.1",
                    "Agent " + id,
                    LOGIN_AT.plusNanos(id)
            );
        }

        PageResult<LoginLogResponse> result = service.pageLoginLogs(
                new LoginLogPageRequest(null, null, null, null, 1L, 500L));

        assertThat(result.getSize()).isEqualTo(200);
        assertThat(result.getTotal()).isEqualTo(201);
        assertThat(result.getRecords()).hasSize(200);
        assertThat(result.getRecords().get(0).id()).isEqualTo("201");
        assertThat(result.getRecords().get(199).id()).isEqualTo("2");
    }

    @Test
    void pageIsReadOnlyAndDoesNotMutateLoginLogData() throws Exception {
        insertLogin(101L, "admin", 55L, "SUCCESS", null, "127.0.0.1", "Mozilla/5.0", LOGIN_AT);
        List<String> before = allLoginRows();

        service.pageLoginLogs(new LoginLogPageRequest(null, null, null, null, 1L, 20L));

        assertThat(allLoginRows()).isEqualTo(before);
    }

    @Test
    void controllerExposesLoginLogPageWithPermissionAndSuccessContract() throws Exception {
        LoginLogController controller = new LoginLogController(service);
        LoginLogPageRequest request = new LoginLogPageRequest(null, null, null, null, 1L, 20L);

        Result<PageResult<LoginLogResponse>> result = controller.page(request);

        assertThat(result.getCode()).isEqualTo(0);
        assertThat(result.getData().getRecords()).isEmpty();
        assertThat(result.getData().getTotal()).isZero();
        assertThat(controller.getClass().getAnnotation(RestController.class)).isNotNull();
        assertThat(controller.getClass().getAnnotation(RequestMapping.class).value())
                .containsExactly("/api/system");
        Method page = LoginLogController.class.getMethod("page", LoginLogPageRequest.class);
        assertThat(page.getAnnotation(GetMapping.class).value()).containsExactly("/login-logs");
        assertThat(page.getAnnotation(PreAuthorize.class).value())
                .isEqualTo("hasAuthority('PERMISSION_system:login-log:list')");
    }

    private void createLoginLogTable() throws SQLException {
        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement()) {
            statement.execute("""
                    CREATE TABLE sys_login_log (
                      id BIGINT NOT NULL PRIMARY KEY,
                      username VARCHAR(64) NOT NULL,
                      user_id BIGINT NULL,
                      login_result VARCHAR(32) NOT NULL,
                      failure_reason VARCHAR(255) NULL,
                      ip VARCHAR(64) NULL,
                      user_agent VARCHAR(512) NULL,
                      login_at TIMESTAMP(6) NOT NULL
                    )
                    """);
        }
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

    private void seedScopedLoginFixture() {
        seedScopedLoginFixture(ROOT_ORG_PATH, ROOT_ORG_PATH + CHILD_ORG_ID + "/", SIBLING_ORG_PATH);
    }

    private void seedScopedLoginFixture(
            String rootOrgPath,
            String childOrgPath,
            String siblingOrgPath
    ) {
        insertOrg(ROOT_ORG_ID, rootOrgPath);
        insertOrg(CHILD_ORG_ID, childOrgPath);
        insertOrg(SIBLING_ORG_ID, siblingOrgPath);
        insertUser(CURRENT_USER_ID, ROOT_ORG_ID);
        insertUser(51L, ROOT_ORG_ID);
        insertUser(52L, CHILD_ORG_ID);
        insertUser(SIBLING_USER_ID, SIBLING_ORG_ID);

        insertLogin(
                CURRENT_USER_ID,
                "current",
                CURRENT_USER_ID,
                "SUCCESS",
                null,
                "127.0.0.1",
                "Agent current",
                LOGIN_AT
        );
        insertLogin(
                51L,
                "root-peer",
                51L,
                "SUCCESS",
                null,
                "127.0.0.1",
                "Agent root",
                LOGIN_AT.plusNanos(1)
        );
        insertLogin(
                52L,
                "child-user",
                52L,
                "SUCCESS",
                null,
                "127.0.0.1",
                "Agent child",
                LOGIN_AT.plusNanos(2)
        );
        insertLogin(
                SIBLING_USER_ID,
                "sibling-user",
                SIBLING_USER_ID,
                "SUCCESS",
                null,
                "127.0.0.1",
                "Agent sibling",
                LOGIN_AT.plusNanos(3)
        );
        insertLogin(
                900L,
                "unknown-user",
                null,
                "FAILED",
                "User does not exist",
                "127.0.0.1",
                "Agent unknown",
                LOGIN_AT.plusNanos(4)
        );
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

    private LoginLogPageRequest pageRequest() {
        return new LoginLogPageRequest(null, null, null, null, 1L, 20L);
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

    private void insertLogin(
            Long id,
            String username,
            Long userId,
            String loginResult,
            String failureReason,
            String ip,
            String userAgent,
            LocalDateTime loginAt
    ) {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement("""
                        INSERT INTO sys_login_log(
                          id, username, user_id, login_result, failure_reason, ip, user_agent, login_at
                        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                        """)) {
            statement.setLong(1, id);
            statement.setString(2, username);
            if (userId == null) {
                statement.setNull(3, java.sql.Types.BIGINT);
            } else {
                statement.setLong(3, userId);
            }
            statement.setString(4, loginResult);
            statement.setString(5, failureReason);
            statement.setString(6, ip);
            statement.setString(7, userAgent);
            statement.setObject(8, loginAt);
            assertThat(statement.executeUpdate()).isEqualTo(1);
        } catch (SQLException exception) {
            throw new IllegalStateException("Could not seed login log", exception);
        }
    }

    private List<String> allLoginRows() throws SQLException {
        List<String> rows = new ArrayList<>();
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(
                        "SELECT * FROM sys_login_log ORDER BY id");
                ResultSet result = statement.executeQuery()) {
            while (result.next()) {
                rows.add(String.join(
                        "|",
                        String.valueOf(result.getLong("id")),
                        result.getString("username"),
                        String.valueOf(result.getObject("user_id", Long.class)),
                        result.getString("login_result"),
                        String.valueOf(result.getString("failure_reason")),
                        String.valueOf(result.getString("ip")),
                        String.valueOf(result.getString("user_agent")),
                        result.getObject("login_at", LocalDateTime.class).toString()
                ));
            }
        }
        return rows;
    }
}
