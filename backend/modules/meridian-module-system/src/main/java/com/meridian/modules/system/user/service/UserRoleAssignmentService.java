package com.meridian.modules.system.user.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.meridian.modules.system.shared.entity.SysRoleEntity;
import com.meridian.modules.system.shared.entity.SysUserEntity;
import com.meridian.modules.system.shared.service.SystemPermissionService;
import com.meridian.modules.system.user.dto.UserRoleAssignRequest;
import com.meridian.modules.system.user.mapper.SysUserRoleMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

@Service
public class UserRoleAssignmentService {
    private final UserAdminValidator validator;
    private final SystemPermissionService permissionService;
    private final SysUserRoleMapper userRoleMapper;
    private final TransactionTemplate transactionTemplate;

    public UserRoleAssignmentService(
            UserAdminValidator validator,
            SystemPermissionService permissionService,
            SysUserRoleMapper userRoleMapper,
            TransactionTemplate transactionTemplate
    ) {
        this.validator = validator;
        this.permissionService = permissionService;
        this.userRoleMapper = userRoleMapper;
        this.transactionTemplate = transactionTemplate;
    }

    public void assignUserRoles(Long userId, UserRoleAssignRequest request) {
        var scope = validator.currentDataScope();
        Long currentUserId = scope.userId();
        LinkedHashSet<Long> requestedRoleIds = validator.parseRoleIds(request.roleIds());
        SysUserEntity targetUser = validator.requireActiveUser(userId);
        validator.requireUserInScope(scope, targetUser);
        Map<Long, SysRoleEntity> availableRoles = validator.requireActiveRoles(requestedRoleIds);
        validator.enforceRoleTransition(
                currentUserId,
                userId,
                validator.requestIncludesSuperAdmin(availableRoles),
                permissionService.isSuperAdmin(userId)
        );

        transactionTemplate.executeWithoutResult(status -> replaceUserRoles(userId, requestedRoleIds));
    }

    void replaceUserRoles(Long userId, Set<Long> roleIds) {
        userRoleMapper.deleteByUserId(userId);
        for (Long roleId : roleIds) {
            userRoleMapper.insertAssignedRole(IdWorker.getId(), userId, roleId);
        }
    }
}
