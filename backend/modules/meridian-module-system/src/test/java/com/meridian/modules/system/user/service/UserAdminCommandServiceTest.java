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
import com.meridian.modules.system.user.mapper.SysUserRoleMapper;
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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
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
