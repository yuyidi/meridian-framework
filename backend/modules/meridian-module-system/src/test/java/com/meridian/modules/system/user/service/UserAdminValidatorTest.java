package com.meridian.modules.system.user.service;

import com.meridian.modules.system.datascope.service.DataScopeGuard;
import com.meridian.modules.system.datascope.service.DataScopeResolver;
import com.meridian.modules.system.shared.service.SystemPermissionService;
import com.meridian.modules.system.shared.mapper.SysOrgMapper;
import com.meridian.modules.system.shared.mapper.SysRoleMapper;
import com.meridian.modules.system.shared.mapper.SysUserMapper;
import com.meridian.modules.system.shared.model.DataScope;
import com.meridian.modules.system.shared.model.DataScopeContext;
import com.meridian.platform.core.error.StandardErrorCode;
import com.meridian.platform.core.exception.BusinessException;
import com.meridian.platform.security.user.CurrentPrincipal;
import com.meridian.platform.security.user.MeridianAuthenticationToken;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

class UserAdminValidatorTest {
    private static final Long CURRENT_USER_ID = 50L;

    private DataScopeResolver dataScopeResolver;
    private UserAdminValidator validator;

    @BeforeEach
    void setUp() {
        dataScopeResolver = Mockito.mock(DataScopeResolver.class);
        validator = new UserAdminValidator(
                Mockito.mock(SysUserMapper.class),
                Mockito.mock(SysRoleMapper.class),
                Mockito.mock(SysOrgMapper.class),
                dataScopeResolver,
                new DataScopeGuard(),
                Mockito.mock(SystemPermissionService.class),
                "admin"
        );
        SecurityContextHolder.getContext().setAuthentication(new MeridianAuthenticationToken(
                new CurrentPrincipal(CURRENT_USER_ID, "current"),
                List.of()
        ));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void currentDataScopeResolvesTheAuthenticatedPrincipal() {
        DataScopeContext scope = new DataScopeContext(
                CURRENT_USER_ID,
                7L,
                "/root",
                DataScope.ALL
        );
        when(dataScopeResolver.resolve(CURRENT_USER_ID)).thenReturn(scope);

        assertThat(validator.currentDataScope()).isEqualTo(scope);
    }

    @Test
    void parseRoleIdsRejectsInvalidInputWithTheValidationErrorCode() {
        assertThatThrownBy(() -> validator.parseRoleIds(Set.of("2", "not-a-number")))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getErrorCode().getCode())
                            .isEqualTo(StandardErrorCode.COMMON_VALIDATION_ERROR.getCode());
                    assertThat(exception.getMessage())
                            .isEqualTo("Role ID must be a valid numeric string: not-a-number");
                });
    }

    @Test
    void normalizeRoleIdsRequiresAtLeastOneRole() {
        assertThatThrownBy(() -> validator.normalizeRoleIds(Set.of()))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getErrorCode().getCode())
                            .isEqualTo(StandardErrorCode.COMMON_VALIDATION_ERROR.getCode());
                    assertThat(exception.getMessage()).isEqualTo("At least one role ID is required");
                });
    }
}
