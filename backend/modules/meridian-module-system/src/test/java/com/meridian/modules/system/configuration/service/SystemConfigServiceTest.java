package com.meridian.modules.system.configuration.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.meridian.modules.system.configuration.dto.ConfigResponse;
import com.meridian.modules.system.configuration.dto.ConfigUpdateItemRequest;
import com.meridian.modules.system.configuration.dto.ConfigUpdateRequest;
import com.meridian.modules.system.configuration.entity.SysConfigEntity;
import com.meridian.modules.system.configuration.mapper.SysConfigMapper;
import com.meridian.modules.system.configuration.web.ConfigController;
import com.meridian.platform.core.error.StandardErrorCode;
import com.meridian.platform.core.exception.BusinessException;
import com.meridian.platform.core.result.Result;
import org.springframework.security.access.prepost.PreAuthorize;
import com.meridian.platform.security.user.CurrentPrincipal;
import com.meridian.platform.security.user.MeridianAuthenticationToken;
import java.lang.reflect.Method;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mockito;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

class SystemConfigServiceTest {
    private static final Long CURRENT_USER_ID = 50L;
    private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 11, 24, 9, 30);

    private SysConfigMapper configMapper;
    private PlatformTransactionManager transactionManager;
    private TransactionTemplate transactionTemplate;
    private SystemConfigService service;

    @BeforeEach
    void setUp() {
        configMapper = Mockito.mock(SysConfigMapper.class);
        transactionManager = Mockito.mock(PlatformTransactionManager.class);
        transactionTemplate = new TransactionTemplate(transactionManager);
        service = new SystemConfigService(configMapper, transactionTemplate);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void listReturnsExistingConfigRows() {
        when(configMapper.selectAll()).thenReturn(List.of(
                config(1L, "site.name", "站点名称", "Meridian Framework", "Default site name"),
                config(2L, "system.default-home", "默认首页", "/", "Default workbench route")
        ));

        List<ConfigResponse> response = service.listConfigs();

        assertThat(response).containsExactly(
                new ConfigResponse(
                        "1",
                        "site.name",
                        "站点名称",
                        "Meridian Framework",
                        "string",
                        "Default site name"
                ),
                new ConfigResponse(
                        "2",
                        "system.default-home",
                        "默认首页",
                        "/",
                        "string",
                        "Default workbench route"
                )
        );
    }

    @Test
    void updateModifiesAllowedKeys() {
        currentUser(CURRENT_USER_ID);
        SysConfigEntity siteName = config(1L, "site.name", "站点名称", "Meridian Framework", "Default site name");
        SysConfigEntity defaultHome = config(2L, "system.default-home", "默认首页", "/", "Default workbench route");
        when(configMapper.selectByConfigKeys(List.of("site.name", "system.default-home")))
                .thenReturn(List.of(siteName, defaultHome));
        when(configMapper.updateById(any(SysConfigEntity.class))).thenReturn(1);
        TransactionStatus transaction = Mockito.mock(TransactionStatus.class);
        when(transactionManager.getTransaction(any())).thenReturn(transaction);

        service.updateConfigs(new ConfigUpdateRequest(List.of(
                new ConfigUpdateItemRequest("site.name", "Meridian Enterprise Framework"),
                new ConfigUpdateItemRequest("system.default-home", "/dashboard")
        )));

        assertThat(siteName.getConfigValue()).isEqualTo("Meridian Enterprise Framework");
        assertThat(defaultHome.getConfigValue()).isEqualTo("/dashboard");
        verify(configMapper).updateById(siteName);
        verify(configMapper).updateById(defaultHome);
    }

    @Test
    void updateRejectsUnknownKeys() {
        currentUser(CURRENT_USER_ID);

        assertThatThrownBy(() -> service.updateConfigs(new ConfigUpdateRequest(List.of(
                new ConfigUpdateItemRequest("feature.disabled", "true")
        ))))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getErrorCode()).isEqualTo(StandardErrorCode.COMMON_VALIDATION_ERROR);
                    assertThat(exception.getErrorCode().getCode()).isEqualTo("COMMON_0002");
                    assertThat(exception.getMessage()).contains("Unsupported system configuration key");
                });

        verify(configMapper, never()).updateById(any(SysConfigEntity.class));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "token.access-token-ttl-seconds",
            "token.refresh-token-ttl-seconds",
            "security.password.min-length",
            "security.password.require-digit",
            "security.password.require-letter"
    })
    void updateRejectsSecurityCriticalKeys(String configKey) {
        currentUser(CURRENT_USER_ID);

        assertThatThrownBy(() -> service.updateConfigs(new ConfigUpdateRequest(List.of(
                new ConfigUpdateItemRequest(configKey, "1")
        ))))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getErrorCode()).isEqualTo(StandardErrorCode.COMMON_VALIDATION_ERROR);
                    assertThat(exception.getErrorCode().getCode()).isEqualTo("COMMON_0002");
                    assertThat(exception.getMessage()).contains("security-critical");
                });

        verify(configMapper, never()).updateById(any(SysConfigEntity.class));
    }

    @Test
    void updateRunsAllAllowedChangesInOneTransaction() {
        currentUser(CURRENT_USER_ID);
        SysConfigEntity siteName = config(1L, "site.name", "站点名称", "Meridian Framework", "Default site name");
        SysConfigEntity defaultHome = config(2L, "system.default-home", "默认首页", "/", "Default workbench route");
        when(configMapper.selectByConfigKeys(List.of("site.name", "system.default-home")))
                .thenReturn(List.of(siteName, defaultHome));
        when(configMapper.updateById(any(SysConfigEntity.class))).thenReturn(1);
        TransactionStatus transaction = Mockito.mock(TransactionStatus.class);
        when(transactionManager.getTransaction(any())).thenReturn(transaction);

        service.updateConfigs(new ConfigUpdateRequest(List.of(
                new ConfigUpdateItemRequest("site.name", "Meridian Enterprise Framework"),
                new ConfigUpdateItemRequest("system.default-home", "/dashboard")
        )));

        InOrder ordered = inOrder(transactionManager, configMapper);
        ordered.verify(transactionManager, Mockito.times(1)).getTransaction(any());
        ordered.verify(configMapper).updateById(siteName);
        ordered.verify(configMapper).updateById(defaultHome);
        ordered.verify(transactionManager, Mockito.times(1)).commit(transaction);
        verify(transactionManager, never()).rollback(transaction);
    }

    @Test
    void updatePopulatesUpdatedByAndUpdatedAt() {
        currentUser(CURRENT_USER_ID);
        SysConfigEntity siteName = config(1L, "site.name", "站点名称", "Meridian Framework", "Default site name");
        when(configMapper.selectByConfigKeys(List.of("site.name"))).thenReturn(List.of(siteName));
        when(configMapper.updateById(any(SysConfigEntity.class))).thenReturn(1);
        TransactionStatus transaction = Mockito.mock(TransactionStatus.class);
        when(transactionManager.getTransaction(any())).thenReturn(transaction);

        service.updateConfigs(new ConfigUpdateRequest(List.of(
                new ConfigUpdateItemRequest("site.name", "Meridian Enterprise Framework")
        )));

        ArgumentCaptor<SysConfigEntity> savedConfig = ArgumentCaptor.forClass(SysConfigEntity.class);
        verify(configMapper).updateById(savedConfig.capture());
        assertThat(savedConfig.getValue().getUpdatedBy()).isEqualTo(CURRENT_USER_ID);
        assertThat(savedConfig.getValue().getUpdatedAt()).isNotNull();
    }

    @Test
    void controllerExposesConfigEndpointsWithPermissionsAndSuccessContract() throws Exception {
        SystemConfigService configService = Mockito.mock(SystemConfigService.class);
        List<ConfigResponse> configs = List.of(
                new ConfigResponse("1", "site.name", "站点名称", "Meridian Framework", "string", "Default site name")
        );
        when(configService.listConfigs()).thenReturn(configs);
        ConfigUpdateRequest request = new ConfigUpdateRequest(List.of(
                new ConfigUpdateItemRequest("site.name", "Meridian Enterprise Framework")
        ));
        ConfigController controller = new ConfigController(configService);

        Result<List<ConfigResponse>> listResult = controller.list();
        Result<Void> updateResult = controller.update(request);

        assertThat(listResult.getCode()).isEqualTo(0);
        assertThat(listResult.getData()).isSameAs(configs);
        assertThat(updateResult.getCode()).isEqualTo(0);
        assertThat(updateResult.getData()).isNull();
        verify(configService).updateConfigs(request);

        assertThat(ConfigController.class.getAnnotation(RestController.class)).isNotNull();
        assertThat(ConfigController.class.getAnnotation(RequestMapping.class).value())
                .containsExactly("/api/system");
        Method list = ConfigController.class.getMethod("list");
        assertThat(list.getAnnotation(org.springframework.web.bind.annotation.GetMapping.class).value())
                .containsExactly("/configs");
        assertThat(list.getAnnotation(PreAuthorize.class).value())
                .isEqualTo("hasAuthority('PERMISSION_system:config:list')");
        Method update = ConfigController.class.getMethod("update", ConfigUpdateRequest.class);
        assertThat(update.getAnnotation(PutMapping.class).value()).containsExactly("/configs");
        assertThat(update.getAnnotation(PreAuthorize.class).value())
                .isEqualTo("hasAuthority('PERMISSION_system:config:update')");
        assertThat(update.getParameters()[0].getAnnotation(jakarta.validation.Valid.class)).isNotNull();
        assertThat(update.getParameters()[0]
                .getAnnotation(org.springframework.web.bind.annotation.RequestBody.class)).isNotNull();
    }

    @Test
    void updateRejectsAllowedKeysThatDoNotExistInDatabase() {
        currentUser(CURRENT_USER_ID);
        when(configMapper.selectByConfigKeys(List.of("site.name"))).thenReturn(List.of());
        TransactionStatus transaction = Mockito.mock(TransactionStatus.class);
        when(transactionManager.getTransaction(any())).thenReturn(transaction);

        assertThatThrownBy(() -> service.updateConfigs(new ConfigUpdateRequest(List.of(
                new ConfigUpdateItemRequest("site.name", "Meridian Enterprise Framework")
        ))))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getErrorCode()).isEqualTo(StandardErrorCode.COMMON_VALIDATION_ERROR);
                    assertThat(exception.getErrorCode().getCode()).isEqualTo("COMMON_0002");
                });

        verify(configMapper, never()).updateById(any(SysConfigEntity.class));
        verify(transactionManager, never()).commit(transaction);
    }

    private void currentUser(Long userId) {
        SecurityContextHolder.getContext().setAuthentication(new MeridianAuthenticationToken(
                new CurrentPrincipal(userId, "current"), List.of()));
    }

    private SysConfigEntity config(
            Long id,
            String configKey,
            String configName,
            String configValue,
            String description
    ) {
        SysConfigEntity config = new SysConfigEntity();
        config.setId(id);
        config.setConfigKey(configKey);
        config.setConfigName(configName);
        config.setConfigValue(configValue);
        config.setValueType("string");
        config.setDescription(description);
        config.setCreatedAt(CREATED_AT);
        return config;
    }
}
