package com.meridian.modules.system.user.service;

import com.meridian.modules.system.profile.mapper.ProfileRefreshTokenMapper;
import com.meridian.modules.system.shared.entity.SysOrgEntity;
import com.meridian.modules.system.shared.entity.SysRoleEntity;
import com.meridian.modules.system.shared.entity.SysUserEntity;
import com.meridian.modules.system.shared.mapper.SysUserMapper;
import com.meridian.modules.system.shared.model.DataScopeContext;
import com.meridian.modules.system.shared.service.SystemPermissionService;
import com.meridian.modules.system.user.dto.UserCreateRequest;
import com.meridian.modules.system.user.dto.UserDetailResponse;
import com.meridian.modules.system.user.dto.UserResetPasswordRequest;
import com.meridian.modules.system.user.dto.UserStatusRequest;
import com.meridian.modules.system.user.dto.UserUpdateRequest;
import com.meridian.modules.system.user.mapper.SysUserRoleMapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.meridian.platform.core.exception.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class UserAdminCommandServiceTest {
    private static final Long CURRENT_USER_ID = 50L;

    private UserAdminValidator validator;
    private UserAdminAssembler assembler;
    private UserRoleAssignmentService roleAssignmentService;
    private SysUserMapper userMapper;
    private SysUserRoleMapper userRoleMapper;
    private SystemPermissionService permissionService;
    private PasswordEncoder passwordEncoder;
    private ProfileRefreshTokenMapper refreshTokenMapper;
    private UserAdminCommandService commandService;

    @BeforeEach
    void setUp() {
        validator = Mockito.mock(UserAdminValidator.class);
        assembler = Mockito.mock(UserAdminAssembler.class);
        roleAssignmentService = Mockito.mock(UserRoleAssignmentService.class);
        userMapper = Mockito.mock(SysUserMapper.class);
        userRoleMapper = Mockito.mock(SysUserRoleMapper.class);
        permissionService = Mockito.mock(SystemPermissionService.class);
        passwordEncoder = Mockito.mock(PasswordEncoder.class);
        refreshTokenMapper = Mockito.mock(ProfileRefreshTokenMapper.class);
        commandService = new UserAdminCommandService(
                validator,
                assembler,
                roleAssignmentService,
                userMapper,
                userRoleMapper,
                permissionService,
                passwordEncoder,
                new TransactionTemplate(Mockito.mock(PlatformTransactionManager.class)),
                refreshTokenMapper
        );
    }

    @Test
    void createPersistsTheCommandAndDelegatesRoleReplacement() {
        DataScopeContext scope = new DataScopeContext(CURRENT_USER_ID, 7L, "/root", null);
        SysOrgEntity organization = activeOrganization();
        SysRoleEntity role = role(2L, "Operator");
        LinkedHashSet<Long> roleIds = new LinkedHashSet<>(Set.of(2L));
        UserDetailResponse response = new UserDetailResponse(
                "60",
                "alice",
                "Alice",
                "a***@example.com",
                "138****0000",
                "7",
                "Operations",
                1,
                List.of("2"),
                List.of("Operator"),
                null,
                LocalDateTime.of(2026, 11, 23, 9, 30),
                "Created"
        );
        when(validator.currentDataScope()).thenReturn(scope);
        when(validator.requireActiveOrganizationInScope(scope, "7")).thenReturn(organization);
        when(validator.parseRoleIds(Set.of("2"))).thenReturn(roleIds);
        when(validator.requireActiveRoles(roleIds)).thenReturn(Map.of(2L, role));
        when(passwordEncoder.encode("strong-password")).thenReturn("encoded-password");
        when(userMapper.insert(any(SysUserEntity.class))).thenAnswer(invocation -> {
            SysUserEntity user = invocation.getArgument(0);
            user.setId(60L);
            user.setCreatedAt(LocalDateTime.of(2026, 11, 23, 9, 30));
            return 1;
        });
        when(assembler.toDetailResponse(any(SysUserEntity.class))).thenReturn(response);

        UserDetailResponse actual = commandService.create(new UserCreateRequest(
                "alice",
                "Alice",
                "strong-password",
                "alice@example.com",
                "13800000000",
                "7",
                Set.of("2"),
                1,
                "Created"
        ));

        assertThat(actual).isEqualTo(response);
        ArgumentCaptor<SysUserEntity> userCaptor = ArgumentCaptor.forClass(SysUserEntity.class);
        verify(userMapper).insert(userCaptor.capture());
        SysUserEntity persistedUser = userCaptor.getValue();
        assertThat(persistedUser.getUsername()).isEqualTo("alice");
        assertThat(persistedUser.getPasswordHash()).isEqualTo("encoded-password");
        assertThat(persistedUser.getNickname()).isEqualTo("Alice");
        assertThat(persistedUser.getOrgId()).isEqualTo(7L);
        assertThat(persistedUser.getStatus()).isEqualTo(1);
        assertThat(persistedUser.getRemark()).isEqualTo("Created");
        verify(roleAssignmentService).replaceUserRoles(60L, roleIds);
        verify(validator).requireRoleAssignmentPermission(CURRENT_USER_ID);
        verify(validator).enforceRoleTransition(eq(CURRENT_USER_ID), anyLong(), eq(false), eq(false));
        verify(validator).requireValidNewPassword("strong-password", "alice");
        verify(validator).requireValidStatus(1);
    }

    @Test
    void updatePersistsTheCommandAndReplacesChangedRoles() {
        DataScopeContext scope = new DataScopeContext(CURRENT_USER_ID, 7L, "/root", null);
        SysOrgEntity organization = activeOrganization();
        SysUserEntity user = existingUser(61L, "bob");
        LinkedHashSet<Long> requestedRoleIds = new LinkedHashSet<>(Set.of(3L));
        UserDetailResponse response = new UserDetailResponse(
                "61",
                "bob",
                "Robert",
                "b***@example.com",
                "139****1111",
                "7",
                "Operations",
                1,
                List.of("3"),
                List.of("Reviewer"),
                null,
                LocalDateTime.of(2026, 11, 23, 10, 0),
                "Updated"
        );
        when(validator.currentDataScope()).thenReturn(scope);
        when(validator.requireExistingUser(61L)).thenReturn(user);
        when(validator.requireActiveOrganizationInScope(scope, "7")).thenReturn(organization);
        when(validator.parseRoleIds(Set.of("3"))).thenReturn(requestedRoleIds);
        when(userRoleMapper.selectRoleIdsByUserId(61L)).thenReturn(List.of(2L));
        when(assembler.toDetailResponse(user)).thenReturn(response);

        UserDetailResponse actual = commandService.update(61L, new UserUpdateRequest(
                "Robert",
                "bob@example.com",
                "13900001111",
                "7",
                Set.of("3"),
                "Updated"
        ));

        assertThat(actual).isEqualTo(response);
        assertThat(user.getNickname()).isEqualTo("Robert");
        assertThat(user.getEmail()).isEqualTo("bob@example.com");
        assertThat(user.getPhone()).isEqualTo("13900001111");
        assertThat(user.getOrgId()).isEqualTo(7L);
        assertThat(user.getRemark()).isEqualTo("Updated");
        @SuppressWarnings("unchecked")
        ArgumentCaptor<UpdateWrapper<SysUserEntity>> updateCaptor =
                ArgumentCaptor.forClass((Class) UpdateWrapper.class);
        verify(userMapper).update(isNull(), updateCaptor.capture());
        UpdateWrapper<SysUserEntity> update = updateCaptor.getValue();
        assertThat(update.getSqlSet()).contains(
                "nickname=#{ew.paramNameValuePairs.",
                "email=#{ew.paramNameValuePairs.",
                "phone=#{ew.paramNameValuePairs.",
                "org_id=#{ew.paramNameValuePairs.",
                "remark=#{ew.paramNameValuePairs."
        );
        assertThat(update.getParamNameValuePairs()).containsValues(
                "Robert",
                "bob@example.com",
                "13900001111",
                7L,
                "Updated"
        );
        assertThat(update.getSqlSegment()).contains("id = #{ew.paramNameValuePairs.");
        verify(roleAssignmentService).replaceUserRoles(61L, requestedRoleIds);
        verify(validator).requireRoleAssignmentPermission(CURRENT_USER_ID);
        verify(validator).enforceRoleTransition(CURRENT_USER_ID, 61L, false, false);
    }

    @Test
    void deleteDeletesAnAuthorizedExistingUser() {
        DataScopeContext scope = new DataScopeContext(CURRENT_USER_ID, 7L, "/root", null);
        SysUserEntity user = existingUser(61L, "bob");
        when(validator.currentDataScope()).thenReturn(scope);
        when(validator.requireExistingUser(61L)).thenReturn(user);
        when(permissionService.isSuperAdmin(CURRENT_USER_ID)).thenReturn(true);

        commandService.delete(61L);

        verify(validator).requireUserInScope(scope, user);
        verify(validator).targetIsSuperAdminIgnoringStatus(61L);
        verify(userMapper).deleteById(61L);
    }

    @Test
    void deleteRejectsDeletingTheCurrentUser() {
        DataScopeContext scope = new DataScopeContext(CURRENT_USER_ID, 7L, "/root", null);
        SysUserEntity user = existingUser(CURRENT_USER_ID, "current");
        when(validator.currentDataScope()).thenReturn(scope);
        when(validator.requireExistingUser(CURRENT_USER_ID)).thenReturn(user);

        assertThatThrownBy(() -> commandService.delete(CURRENT_USER_ID))
                .isInstanceOf(BusinessException.class)
                .hasMessage("A user cannot delete their own account");

        verify(userMapper, never()).deleteById(CURRENT_USER_ID);
    }

    @Test
    void changeStatusPersistsTheRequestedStatus() {
        DataScopeContext scope = new DataScopeContext(CURRENT_USER_ID, 7L, "/root", null);
        SysUserEntity user = existingUser(61L, "bob");
        when(validator.currentDataScope()).thenReturn(scope);
        when(validator.requireExistingUser(61L)).thenReturn(user);

        commandService.changeStatus(61L, new UserStatusRequest(0));

        verify(validator).requireValidStatus(0);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<UpdateWrapper<SysUserEntity>> updateCaptor =
                ArgumentCaptor.forClass((Class) UpdateWrapper.class);
        verify(userMapper).update(isNull(), updateCaptor.capture());
        UpdateWrapper<SysUserEntity> update = updateCaptor.getValue();
        assertThat(update.getSqlSet()).contains("status=#{ew.paramNameValuePairs.");
        assertThat(update.getParamNameValuePairs()).containsValues(0);
        assertThat(update.getSqlSegment()).contains("id = #{ew.paramNameValuePairs.");
    }

    @Test
    void changeStatusRejectsDisablingTheCurrentUser() {
        DataScopeContext scope = new DataScopeContext(CURRENT_USER_ID, 7L, "/root", null);
        SysUserEntity user = existingUser(CURRENT_USER_ID, "current");
        when(validator.currentDataScope()).thenReturn(scope);
        when(validator.requireExistingUser(CURRENT_USER_ID)).thenReturn(user);

        assertThatThrownBy(() -> commandService.changeStatus(
                CURRENT_USER_ID,
                new UserStatusRequest(0)
        ))
                .isInstanceOf(BusinessException.class)
                .hasMessage("A user cannot disable their own account");

        verify(userMapper, never()).update(any(), any(UpdateWrapper.class));
    }

    @Test
    void resetPasswordEncodesThePasswordAndRevokesRefreshTokens() {
        DataScopeContext scope = new DataScopeContext(CURRENT_USER_ID, 7L, "/root", null);
        SysUserEntity user = existingUser(61L, "bob");
        when(validator.currentDataScope()).thenReturn(scope);
        when(validator.requireExistingUser(61L)).thenReturn(user);
        when(passwordEncoder.encode("reset-strong-password")).thenReturn("encoded-reset-password");
        when(userMapper.update(any(), any(UpdateWrapper.class))).thenReturn(1);

        commandService.resetPassword(61L, new UserResetPasswordRequest("reset-strong-password"));

        verify(validator).requireValidNewPassword("reset-strong-password", "bob");
        @SuppressWarnings("unchecked")
        ArgumentCaptor<UpdateWrapper<SysUserEntity>> updateCaptor =
                ArgumentCaptor.forClass((Class) UpdateWrapper.class);
        verify(userMapper).update(isNull(), updateCaptor.capture());
        UpdateWrapper<SysUserEntity> update = updateCaptor.getValue();
        assertThat(update.getSqlSet()).contains("password_hash=#{ew.paramNameValuePairs.");
        assertThat(update.getParamNameValuePairs()).containsValues("encoded-reset-password");
        assertThat(update.getSqlSegment()).contains("id = #{ew.paramNameValuePairs.");
        verify(refreshTokenMapper).revokeAllByUserId(eq(61L), any(LocalDateTime.class));
    }

    @Test
    void resetPasswordRejectsAResetThatDoesNotUpdateExactlyOneUser() {
        DataScopeContext scope = new DataScopeContext(CURRENT_USER_ID, 7L, "/root", null);
        SysUserEntity user = existingUser(61L, "bob");
        when(validator.currentDataScope()).thenReturn(scope);
        when(validator.requireExistingUser(61L)).thenReturn(user);
        when(userMapper.update(any(), any(UpdateWrapper.class))).thenReturn(0);

        assertThatThrownBy(() -> commandService.resetPassword(
                61L,
                new UserResetPasswordRequest("reset-strong-password")
        ))
                .isInstanceOf(BusinessException.class)
                .hasMessage("User does not exist: 61");

        verify(refreshTokenMapper, never()).revokeAllByUserId(anyLong(), any(LocalDateTime.class));
    }

    private SysUserEntity existingUser(Long id, String username) {
        SysUserEntity user = new SysUserEntity();
        user.setId(id);
        user.setUsername(username);
        user.setNickname("Bob");
        user.setEmail("bob@example.com");
        user.setPhone("13900001111");
        user.setOrgId(7L);
        user.setStatus(1);
        user.setRemark("Existing");
        return user;
    }

    private SysOrgEntity activeOrganization() {
        SysOrgEntity organization = new SysOrgEntity();
        organization.setId(7L);
        organization.setName("Operations");
        organization.setStatus(1);
        organization.setDeleted(0);
        return organization;
    }

    private SysRoleEntity role(Long id, String name) {
        SysRoleEntity role = new SysRoleEntity();
        role.setId(id);
        role.setName(name);
        role.setCode(name.toUpperCase());
        role.setStatus(1);
        role.setDeleted(0);
        return role;
    }
}
