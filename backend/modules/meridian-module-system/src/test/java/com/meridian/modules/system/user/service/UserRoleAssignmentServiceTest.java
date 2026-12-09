package com.meridian.modules.system.user.service;

import com.meridian.modules.system.shared.entity.SysRoleEntity;
import com.meridian.modules.system.shared.entity.SysUserEntity;
import com.meridian.modules.system.shared.service.SystemPermissionService;
import com.meridian.modules.system.shared.model.DataScopeContext;
import com.meridian.modules.system.user.dto.UserRoleAssignRequest;
import com.meridian.modules.system.user.mapper.SysUserRoleMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class UserRoleAssignmentServiceTest {
    private static final Long CURRENT_USER_ID = 50L;
    private static final Long TARGET_USER_ID = 60L;

    private UserAdminValidator validator;
    private SystemPermissionService permissionService;
    private SysUserRoleMapper userRoleMapper;
    private UserRoleAssignmentService assignmentService;

    @BeforeEach
    void setUp() {
        validator = Mockito.mock(UserAdminValidator.class);
        permissionService = Mockito.mock(SystemPermissionService.class);
        userRoleMapper = Mockito.mock(SysUserRoleMapper.class);
        assignmentService = new UserRoleAssignmentService(
                validator,
                permissionService,
                userRoleMapper,
                new TransactionTemplate(Mockito.mock(PlatformTransactionManager.class))
        );
    }

    @Test
    void assignValidatesAndReplacesRolesInsideTheTransaction() {
        DataScopeContext scope = new DataScopeContext(CURRENT_USER_ID, 7L, "/root", null);
        SysUserEntity target = user(TARGET_USER_ID);
        SysRoleEntity role = role(2L);
        LinkedHashSet<Long> roleIds = new LinkedHashSet<>(Set.of(2L));
        when(validator.currentDataScope()).thenReturn(scope);
        when(validator.parseRoleIds(Set.of("2"))).thenReturn(roleIds);
        when(validator.requireActiveUser(TARGET_USER_ID)).thenReturn(target);
        when(validator.requireActiveRoles(roleIds)).thenReturn(Map.of(2L, role));
        when(permissionService.isSuperAdmin(TARGET_USER_ID)).thenReturn(false);
        when(permissionService.isSuperAdmin(CURRENT_USER_ID)).thenReturn(true);

        assignmentService.assignUserRoles(
                TARGET_USER_ID,
                new UserRoleAssignRequest(new LinkedHashSet<>(List.of("2", "2")))
        );

        verify(validator).requireUserInScope(scope, target);
        verify(userRoleMapper).deleteByUserId(TARGET_USER_ID);
        ArgumentCaptor<Long> insertedRoleId = ArgumentCaptor.forClass(Long.class);
        verify(userRoleMapper).insertAssignedRole(anyLong(), eq(TARGET_USER_ID), insertedRoleId.capture());
        assertThat(insertedRoleId.getValue()).isEqualTo(2L);
        inOrder(validator, userRoleMapper).verify(validator).requireActiveUser(TARGET_USER_ID);
        inOrder(validator, userRoleMapper).verify(validator).requireUserInScope(scope, target);
        inOrder(validator, userRoleMapper).verify(userRoleMapper).deleteByUserId(TARGET_USER_ID);
    }

    private SysUserEntity user(Long id) {
        SysUserEntity user = new SysUserEntity();
        user.setId(id);
        user.setUsername("target");
        user.setOrgId(7L);
        user.setStatus(1);
        user.setDeleted(0);
        return user;
    }

    private SysRoleEntity role(Long id) {
        SysRoleEntity role = new SysRoleEntity();
        role.setId(id);
        role.setName("Operator");
        role.setCode("OPERATOR");
        role.setStatus(1);
        role.setDeleted(0);
        return role;
    }
}
