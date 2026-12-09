package com.meridian.modules.system.operationlog.aspect;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import com.meridian.modules.system.operationlog.annotation.OperationLog;
import com.meridian.modules.system.operationlog.dto.OperationLogRecord;
import com.meridian.modules.system.operationlog.service.OperationLogRecorder;
import com.meridian.modules.system.configuration.web.ConfigController;
import com.meridian.modules.system.menu.web.MenuAdminController;
import com.meridian.modules.system.organization.web.OrganizationController;
import com.meridian.modules.system.role.web.RoleController;
import com.meridian.modules.system.user.web.UserAdminController;
import com.meridian.platform.core.error.StandardErrorCode;
import com.meridian.platform.core.exception.BusinessException;
import com.meridian.platform.security.user.CurrentPrincipal;
import com.meridian.platform.security.user.MeridianAuthenticationToken;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Stream;
import org.aspectj.lang.ProceedingJoinPoint;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

class OperationLogAspectTest {
    private OperationLogRecorder recorder;
    private OperationLogAspect aspect;
    private ProceedingJoinPoint joinPoint;
    private MockHttpServletRequest request;

    @BeforeEach
    void setUp() throws Exception {
        recorder = Mockito.mock(OperationLogRecorder.class);
        aspect = new OperationLogAspect(recorder, new ObjectMapper());
        joinPoint = Mockito.mock(ProceedingJoinPoint.class);
        when(joinPoint.getArgs()).thenReturn(new Object[0]);

        request = new MockHttpServletRequest();
        request.setMethod("POST");
        request.setRequestURI("/api/system/users");
        request.setRemoteAddr("192.0.2.10");
        request.addHeader("User-Agent", "Mozilla/5.0");
        request.setAttribute("traceId", "trace-1");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        SecurityContextHolder.getContext().setAuthentication(new MeridianAuthenticationToken(
                new CurrentPrincipal(1L, "admin"),
                java.util.List.of()
        ));
    }

    @AfterEach
    void tearDown() {
        RequestContextHolder.resetRequestAttributes();
        SecurityContextHolder.clearContext();
    }

    @Test
    void recordsUserTraceIdRequestMethodPathAndLatency() throws Throwable {
        when(joinPoint.proceed()).thenReturn("ok");

        Object result = aspect.aroundAnnotatedOperation(joinPoint, sampleAnnotation());

        assertThat(result).isEqualTo("ok");
        ArgumentCaptor<OperationLogRecord> captor = ArgumentCaptor.forClass(OperationLogRecord.class);
        verify(recorder).record(captor.capture());
        OperationLogRecord record = captor.getValue();
        assertThat(record.traceId()).isEqualTo("trace-1");
        assertThat(record.userId()).isEqualTo(1L);
        assertThat(record.username()).isEqualTo("admin");
        assertThat(record.module()).isEqualTo("用户管理");
        assertThat(record.action()).isEqualTo("创建用户");
        assertThat(record.method()).isEqualTo("POST");
        assertThat(record.path()).isEqualTo("/api/system/users");
        assertThat(record.responseCode()).isEqualTo("0");
        assertThat(record.errorMessage()).isNull();
        assertThat(record.costMs()).isGreaterThanOrEqualTo(0L);
        assertThat(record.ip()).isEqualTo("192.0.2.10");
        assertThat(record.userAgent()).isEqualTo("Mozilla/5.0");
    }

    @Test
    void masksSensitiveRequestParameters() throws Throwable {
        when(joinPoint.proceed()).thenReturn("ok");
        Map<String, Object> nested = new LinkedHashMap<>();
        nested.put("newPassword", "new-secret");
        Map<String, Object> parameters = new LinkedHashMap<>();
        parameters.put("username", "new.user");
        parameters.put("password", "secret");
        parameters.put("currentPassword", "current-secret");
        parameters.put("token", "token-secret");
        parameters.put("authorization", "Bearer bearer-secret");
        parameters.put("cookie", "refresh-cookie-secret");
        parameters.put("profile", nested);
        when(joinPoint.getArgs()).thenReturn(new Object[]{parameters});

        aspect.aroundAnnotatedOperation(joinPoint, sampleAnnotation());

        ArgumentCaptor<OperationLogRecord> captor = ArgumentCaptor.forClass(OperationLogRecord.class);
        verify(recorder).record(captor.capture());
        JsonNode sanitized = new ObjectMapper().readTree(captor.getValue().requestParams());
        assertThat(sanitized.path("username").asString()).isEqualTo("new.user");
        assertThat(sanitized.path("password").asString()).isEqualTo("******");
        assertThat(sanitized.path("currentPassword").asString()).isEqualTo("******");
        assertThat(sanitized.path("profile").path("newPassword").asString()).isEqualTo("******");
        assertThat(sanitized.path("token").asString()).isEqualTo("******");
        assertThat(sanitized.path("authorization").asString()).isEqualTo("******");
        assertThat(sanitized.path("cookie").asString()).isEqualTo("******");
        assertThat(captor.getValue().requestParams())
                .doesNotContain("secret")
                .doesNotContain("Bearer bearer-secret")
                .doesNotContain("refresh-cookie-secret");
    }

    @Test
    void recordsBusinessExceptionResponseCode() throws Throwable {
        BusinessException exception = new BusinessException(
                StandardErrorCode.COMMON_VALIDATION_ERROR,
                "Invalid user",
                400
        );
        when(joinPoint.proceed()).thenThrow(exception);

        assertThatThrownBy(() -> aspect.aroundAnnotatedOperation(joinPoint, sampleAnnotation()))
                .isSameAs(exception);

        ArgumentCaptor<OperationLogRecord> captor = ArgumentCaptor.forClass(OperationLogRecord.class);
        verify(recorder).record(captor.capture());
        assertThat(captor.getValue().responseCode()).isEqualTo("COMMON_0002");
        assertThat(captor.getValue().errorMessage()).isEqualTo("Invalid user");
    }

    @Test
    void recordsUnexpectedExceptionErrorMessage() throws Throwable {
        IllegalStateException exception = new IllegalStateException("unexpected failure");
        when(joinPoint.proceed()).thenThrow(exception);

        assertThatThrownBy(() -> aspect.aroundAnnotatedOperation(joinPoint, sampleAnnotation()))
                .isSameAs(exception);

        ArgumentCaptor<OperationLogRecord> captor = ArgumentCaptor.forClass(OperationLogRecord.class);
        verify(recorder).record(captor.capture());
        assertThat(captor.getValue().responseCode()).isEqualTo("COMMON_0001");
        assertThat(captor.getValue().errorMessage()).isEqualTo("unexpected failure");
    }

    @Test
    void logPersistenceFailureDoesNotFailBusinessOperation() throws Throwable {
        when(joinPoint.proceed()).thenReturn("ok");
        doThrow(new IllegalStateException("operation log unavailable"))
                .when(recorder).record(any(OperationLogRecord.class));

        Object result = aspect.aroundAnnotatedOperation(joinPoint, sampleAnnotation());

        assertThat(result).isEqualTo("ok");
    }

    @Test
    void truncatesRequestParametersByUtf8BytesAndErrorMessageByCharacters() throws Throwable {
        when(joinPoint.getArgs()).thenReturn(new Object[]{
                Map.of("value", "参数".repeat(20_001))
        });
        when(joinPoint.proceed()).thenThrow(new IllegalStateException("x".repeat(1_001)));

        assertThatThrownBy(() -> aspect.aroundAnnotatedOperation(joinPoint, sampleAnnotation()))
                .isInstanceOf(IllegalStateException.class);

        ArgumentCaptor<OperationLogRecord> captor = ArgumentCaptor.forClass(OperationLogRecord.class);
        verify(recorder).record(captor.capture());
        assertThat(captor.getValue().requestParams().getBytes(java.nio.charset.StandardCharsets.UTF_8))
                .hasSizeLessThanOrEqualTo(60_000);
        assertThat(captor.getValue().errorMessage()).hasSize(1_000);
    }

    @Test
    void mutatingSystemControllersAreAnnotated() {
        assertAnnotated(ConfigController.class, "update", "系统配置", "更新配置");
        assertAnnotated(OrganizationController.class, "create", "组织管理", "创建组织");
        assertAnnotated(OrganizationController.class, "update", "组织管理", "更新组织");
        assertAnnotated(OrganizationController.class, "delete", "组织管理", "删除组织");
        assertAnnotated(MenuAdminController.class, "create", "菜单管理", "创建菜单");
        assertAnnotated(MenuAdminController.class, "update", "菜单管理", "更新菜单");
        assertAnnotated(MenuAdminController.class, "delete", "菜单管理", "删除菜单");
        assertAnnotated(RoleController.class, "create", "角色管理", "创建角色");
        assertAnnotated(RoleController.class, "update", "角色管理", "更新角色");
        assertAnnotated(RoleController.class, "delete", "角色管理", "删除角色");
        assertAnnotated(RoleController.class, "assignRoleMenus", "角色管理", "分配菜单");
        assertAnnotated(UserAdminController.class, "create", "用户管理", "创建用户");
        assertAnnotated(UserAdminController.class, "update", "用户管理", "更新用户");
        assertAnnotated(UserAdminController.class, "delete", "用户管理", "删除用户");
        assertAnnotated(UserAdminController.class, "changeStatus", "用户管理", "修改状态");
        assertAnnotated(UserAdminController.class, "resetPassword", "用户管理", "重置密码");
        assertAnnotated(UserAdminController.class, "assignUserRoles", "用户管理", "分配角色");
    }

    private OperationLog sampleAnnotation() throws NoSuchMethodException {
        return getClass().getDeclaredMethod("annotatedSample").getAnnotation(OperationLog.class);
    }

    @OperationLog(module = "用户管理", action = "创建用户")
    void annotatedSample() {
    }

    private void assertAnnotated(Class<?> controller, String methodName, String module, String action) {
        Method[] matching = Arrays.stream(controller.getDeclaredMethods())
                .filter(method -> method.getName().equals(methodName))
                .toArray(Method[]::new);
        assertThat(matching).isNotEmpty();
        for (Method method : matching) {
            OperationLog annotation = method.getAnnotation(OperationLog.class);
            assertThat(annotation).isNotNull();
            assertThat(annotation.module()).isEqualTo(module);
            assertThat(annotation.action()).isEqualTo(action);
        }
    }
}
