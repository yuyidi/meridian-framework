package com.meridian.modules.system.profile.service;
import com.meridian.modules.system.shared.service.SystemAuthUserLoader;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.meridian.modules.system.profile.dto.PasswordChangeRequest;
import com.meridian.modules.system.profile.dto.ProfileResponse;
import com.meridian.modules.system.profile.dto.ProfileUpdateRequest;
import com.meridian.modules.system.shared.entity.SysUserEntity;
import com.meridian.modules.system.profile.mapper.ProfileRefreshTokenMapper;
import com.meridian.modules.system.shared.mapper.SysRoleMapper;
import com.meridian.modules.system.shared.mapper.SysUserMapper;
import com.meridian.modules.system.profile.web.ProfileController;
import com.meridian.platform.core.error.StandardErrorCode;
import com.meridian.platform.core.exception.BusinessException;
import com.meridian.platform.core.result.Result;
import org.springframework.security.access.prepost.PreAuthorize;
import com.meridian.platform.security.user.AuthUser;
import com.meridian.platform.security.user.CurrentPrincipal;
import com.meridian.platform.security.user.MeridianAuthenticationToken;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mockito;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

class SystemProfileServiceTest {
    private static final Long USER_ID = 50L;

    private SystemAuthUserLoader authUserLoader;
    private SysUserMapper userMapper;
    private SysRoleMapper roleMapper;
    private ProfileRefreshTokenMapper refreshTokenMapper;
    private PlatformTransactionManager transactionManager;
    private TransactionTemplate transactionTemplate;
    private org.springframework.security.crypto.password.PasswordEncoder passwordEncoder;
    private SystemProfileService service;

    @BeforeEach
    void setUp() {
        authUserLoader = Mockito.mock(SystemAuthUserLoader.class);
        userMapper = Mockito.mock(SysUserMapper.class);
        roleMapper = Mockito.mock(SysRoleMapper.class);
        refreshTokenMapper = Mockito.mock(ProfileRefreshTokenMapper.class);
        transactionManager = Mockito.mock(PlatformTransactionManager.class);
        transactionTemplate = new TransactionTemplate(transactionManager);
        passwordEncoder = Mockito.mock(org.springframework.security.crypto.password.PasswordEncoder.class);
        service = new SystemProfileService(
                authUserLoader,
                userMapper,
                roleMapper,
                refreshTokenMapper,
                transactionTemplate,
                passwordEncoder
        );
        currentUser();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void profileDetailReturnsCurrentUserEmailPhoneAndRoles() {
        activeUser();
        when(userMapper.selectAnyStatusById(USER_ID)).thenReturn(user());
        when(roleMapper.selectRoleCodes(USER_ID)).thenReturn(List.of("SUPER_ADMIN"));

        ProfileResponse profile = service.getProfile(USER_ID);

        assertThat(profile).isEqualTo(new ProfileResponse(
                "50",
                "admin",
                "System Administrator",
                "admin@example.com",
                "13800000000",
                List.of("SUPER_ADMIN")
        ));
    }

    @Test
    void updateChangesOnlyNicknameEmailPhoneAndAuditColumns() {
        activeUser();
        when(userMapper.selectAnyStatusById(USER_ID)).thenReturn(user());
        when(roleMapper.selectRoleCodes(USER_ID)).thenReturn(List.of("SUPER_ADMIN"));
        when(userMapper.update(any(), any(UpdateWrapper.class))).thenReturn(1);
        TransactionStatus transaction = Mockito.mock(TransactionStatus.class);
        when(transactionManager.getTransaction(any())).thenReturn(transaction);
        ProfileUpdateRequest request = new ProfileUpdateRequest(
                "Administrator",
                "new-admin@example.com",
                "13900000000"
        );

        ProfileResponse response = service.updateProfile(USER_ID, request);

        assertThat(response.id()).isEqualTo("50");
        assertThat(response.username()).isEqualTo("admin");
        assertThat(response.nickname()).isEqualTo("Administrator");
        assertThat(response.email()).isEqualTo("new-admin@example.com");
        assertThat(response.phone()).isEqualTo("13900000000");
        assertThat(response.roles()).containsExactly("SUPER_ADMIN");

        ArgumentCaptor<UpdateWrapper<SysUserEntity>> updateCaptor =
                ArgumentCaptor.forClass(UpdateWrapper.class);
        verify(userMapper).update(any(), updateCaptor.capture());
        String sqlSet = updateCaptor.getValue().getSqlSet();
        assertThat(sqlSet).contains("nickname", "email", "phone", "updated_by", "updated_at");
        assertThat(sqlSet)
                .doesNotContain("username")
                .doesNotContain("password_hash")
                .doesNotContain("org_id")
                .doesNotContain("status")
                .doesNotContain("deleted");
    }

    @Test
    void updateRejectsInvalidEmailAndPhone() {
        try (ValidatorFactory validatorFactory = Validation.buildDefaultValidatorFactory()) {
            Validator validator = validatorFactory.getValidator();

            assertThat(validator.validate(new ProfileUpdateRequest("Admin", "invalid-email", "13800000000")))
                    .anySatisfy(violation -> assertThat(violation.getPropertyPath().toString())
                            .isEqualTo("email"));
            assertThat(validator.validate(new ProfileUpdateRequest("Admin", "admin@example.com", "123")))
                    .anySatisfy(violation -> assertThat(violation.getPropertyPath().toString())
                            .isEqualTo("phone"));
        }
    }

    @Test
    void passwordChangeRequiresCorrectCurrentPassword() {
        activeUser();
        when(passwordEncoder.matches("wrong-password", "current-hash")).thenReturn(false);

        assertThatThrownBy(() -> service.changePassword(
                USER_ID,
                new PasswordChangeRequest("wrong-password", "new-strong-password")
        ))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getErrorCode()).isEqualTo(StandardErrorCode.COMMON_VALIDATION_ERROR);
                    assertThat(exception.getMessage()).isEqualTo("Current password is incorrect");
                });

        verify(userMapper, never()).update(any(), any(UpdateWrapper.class));
        verify(refreshTokenMapper, never()).revokeAllByUserId(any(), any());
    }

    @Test
    void passwordChangeRejectsShortNewPassword() {
        try (ValidatorFactory validatorFactory = Validation.buildDefaultValidatorFactory()) {
            Validator validator = validatorFactory.getValidator();

            assertThat(validator.validate(new PasswordChangeRequest("current-password", "short")))
                    .anySatisfy(violation -> assertThat(violation.getPropertyPath().toString())
                            .isEqualTo("newPassword"));
        }
    }

    @Test
    void passwordChangeRejectsPasswordEqualToUsername() {
        activeUser();
        when(passwordEncoder.matches("current-password", "current-hash")).thenReturn(true);

        assertThatThrownBy(() -> service.changePassword(
                USER_ID,
                new PasswordChangeRequest("current-password", "admin")
        ))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getErrorCode()).isEqualTo(StandardErrorCode.COMMON_VALIDATION_ERROR);
                    assertThat(exception.getMessage()).isEqualTo("New password must not equal the username");
                });

        verify(userMapper, never()).update(any(), any(UpdateWrapper.class));
    }

    @Test
    void passwordChangeUpdatesBcryptHashAndRevokesAllRefreshTokens() {
        activeUser();
        when(passwordEncoder.matches("current-password", "current-hash")).thenReturn(true);
        when(passwordEncoder.encode("new-strong-password")).thenReturn("new-bcrypt-hash");
        when(userMapper.update(any(), any(UpdateWrapper.class))).thenReturn(1);
        when(refreshTokenMapper.revokeAllByUserId(any(), any())).thenReturn(3);
        TransactionStatus transaction = Mockito.mock(TransactionStatus.class);
        when(transactionManager.getTransaction(any())).thenReturn(transaction);

        service.changePassword(
                USER_ID,
                new PasswordChangeRequest("current-password", "new-strong-password")
        );

        ArgumentCaptor<UpdateWrapper<SysUserEntity>> updateCaptor =
                ArgumentCaptor.forClass(UpdateWrapper.class);
        verify(userMapper).update(any(), updateCaptor.capture());
        assertThat(updateCaptor.getValue().getSqlSet())
                .contains("password_hash")
                .doesNotContain("username")
                .doesNotContain("org_id")
                .doesNotContain("status");
        verify(passwordEncoder).encode("new-strong-password");
        verify(refreshTokenMapper).revokeAllByUserId(Mockito.eq(USER_ID), any());

        InOrder ordered = inOrder(transactionManager, userMapper, refreshTokenMapper);
        ordered.verify(transactionManager, Mockito.times(1)).getTransaction(any());
        ordered.verify(userMapper).update(any(), any(UpdateWrapper.class));
        ordered.verify(refreshTokenMapper).revokeAllByUserId(any(), any());
        ordered.verify(transactionManager).commit(transaction);
    }

    @Test
    void controllerUsesMeRoutesPermissionsAndOperationLogAnnotations() throws Exception {
        activeUser();
        when(userMapper.selectAnyStatusById(USER_ID)).thenReturn(user());
        when(roleMapper.selectRoleCodes(USER_ID)).thenReturn(List.of("SUPER_ADMIN"));
        ProfileController controller = new ProfileController(service);
        ProfileUpdateRequest updateRequest = new ProfileUpdateRequest(
                "Administrator",
                "admin@example.com",
                "13800000000"
        );
        when(passwordEncoder.matches("current-password", "current-hash")).thenReturn(true);
        when(passwordEncoder.encode("new-strong-password")).thenReturn("new-bcrypt-hash");
        when(userMapper.update(any(), any(UpdateWrapper.class))).thenReturn(1);
        when(refreshTokenMapper.revokeAllByUserId(any(), any())).thenReturn(0);
        TransactionStatus transaction = Mockito.mock(TransactionStatus.class);
        when(transactionManager.getTransaction(any())).thenReturn(transaction);

        Result<ProfileResponse> profile = controller.profile();
        Result<ProfileResponse> update = controller.update(updateRequest);
        Result<Void> password = controller.changePassword(
                new PasswordChangeRequest("current-password", "new-strong-password")
        );

        assertThat(profile.getCode()).isEqualTo(0);
        assertThat(profile.getData().id()).isEqualTo("50");
        assertThat(update.getCode()).isEqualTo(0);
        assertThat(update.getData().nickname()).isEqualTo("Administrator");
        assertThat(password.getCode()).isEqualTo(0);

        assertThat(ProfileController.class.getAnnotation(RestController.class)).isNotNull();
        assertThat(ProfileController.class.getAnnotation(RequestMapping.class).value())
                .containsExactly("/api/me");
        Method profileMethod = ProfileController.class.getMethod("profile");
        assertThat(profileMethod.getAnnotation(GetMapping.class).value()).containsExactly("/profile");
        assertThat(profileMethod.getAnnotation(PreAuthorize.class).value())
                .isEqualTo("hasAuthority('PERMISSION_profile:self:view')");
        Method updateMethod = ProfileController.class.getMethod("update", ProfileUpdateRequest.class);
        assertThat(updateMethod.getAnnotation(PutMapping.class).value()).containsExactly("/profile");
        assertThat(updateMethod.getAnnotation(PreAuthorize.class).value())
                .isEqualTo("hasAuthority('PERMISSION_profile:self:update')");
        assertThat(updateMethod.getAnnotation(com.meridian.modules.system.operationlog.annotation.OperationLog.class).module())
                .isEqualTo("个人中心");
        assertThat(updateMethod.getAnnotation(com.meridian.modules.system.operationlog.annotation.OperationLog.class).action())
                .isEqualTo("更新资料");
        Method passwordMethod = ProfileController.class.getMethod("changePassword", PasswordChangeRequest.class);
        assertThat(passwordMethod.getAnnotation(PatchMapping.class).value()).containsExactly("/password");
        assertThat(passwordMethod.getAnnotation(PreAuthorize.class).value())
                .isEqualTo("hasAuthority('PERMISSION_profile:self:change-password')");
        assertThat(passwordMethod.getAnnotation(com.meridian.modules.system.operationlog.annotation.OperationLog.class).module())
                .isEqualTo("个人中心");
        assertThat(passwordMethod.getAnnotation(com.meridian.modules.system.operationlog.annotation.OperationLog.class).action())
                .isEqualTo("修改密码");
    }

    private void activeUser() {
        when(authUserLoader.findActiveById(USER_ID)).thenReturn(Optional.of(new AuthUser(
                USER_ID,
                "admin",
                "current-hash",
                "System Administrator",
                true
        )));
    }

    private SysUserEntity user() {
        SysUserEntity user = new SysUserEntity();
        user.setId(USER_ID);
        user.setUsername("admin");
        user.setPasswordHash("current-hash");
        user.setNickname("System Administrator");
        user.setEmail("admin@example.com");
        user.setPhone("13800000000");
        user.setOrgId(10L);
        user.setStatus(1);
        user.setDeleted(0);
        return user;
    }

    private void currentUser() {
        SecurityContextHolder.getContext().setAuthentication(new MeridianAuthenticationToken(
                new CurrentPrincipal(USER_ID, "admin"),
                List.of()
        ));
    }
}
