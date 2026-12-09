package com.meridian.modules.system.user.service;

import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.meridian.modules.system.profile.mapper.ProfileRefreshTokenMapper;
import com.meridian.modules.system.shared.entity.SysOrgEntity;
import com.meridian.modules.system.shared.entity.SysRoleEntity;
import com.meridian.modules.system.shared.entity.SysUserEntity;
import com.meridian.modules.system.shared.mapper.SysUserMapper;
import com.meridian.modules.system.shared.service.SystemPermissionService;
import com.meridian.modules.system.user.dto.UserCreateRequest;
import com.meridian.modules.system.user.dto.UserDetailResponse;
import com.meridian.modules.system.user.dto.UserResetPasswordRequest;
import com.meridian.modules.system.user.dto.UserStatusRequest;
import com.meridian.modules.system.user.dto.UserUpdateRequest;
import com.meridian.modules.system.user.mapper.SysUserRoleMapper;
import com.meridian.platform.core.error.StandardErrorCode;
import com.meridian.platform.core.exception.BusinessException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

@Service
public class UserAdminCommandService {
    private final UserAdminValidator validator;
    private final UserAdminAssembler assembler;
    private final UserRoleAssignmentService roleAssignmentService;
    private final SysUserMapper userMapper;
    private final SysUserRoleMapper userRoleMapper;
    private final SystemPermissionService permissionService;
    private final PasswordEncoder passwordEncoder;
    private final TransactionTemplate transactionTemplate;
    private final ProfileRefreshTokenMapper refreshTokenMapper;

    public UserAdminCommandService(
            UserAdminValidator validator,
            UserAdminAssembler assembler,
            UserRoleAssignmentService roleAssignmentService,
            SysUserMapper userMapper,
            SysUserRoleMapper userRoleMapper,
            SystemPermissionService permissionService,
            PasswordEncoder passwordEncoder,
            TransactionTemplate transactionTemplate,
            ProfileRefreshTokenMapper refreshTokenMapper
    ) {
        this.validator = validator;
        this.assembler = assembler;
        this.roleAssignmentService = roleAssignmentService;
        this.userMapper = userMapper;
        this.userRoleMapper = userRoleMapper;
        this.permissionService = permissionService;
        this.passwordEncoder = passwordEncoder;
        this.transactionTemplate = transactionTemplate;
        this.refreshTokenMapper = refreshTokenMapper;
    }

    public UserDetailResponse create(UserCreateRequest request) {
        var scope = validator.currentDataScope();
        Long currentUserId = scope.userId();
        SysOrgEntity organization = validator.requireActiveOrganizationInScope(scope, request.orgId());
        String username = request.username();
        if (userMapper.countDuplicateUsername(username, null) > 0) {
            throw new BusinessException(
                    StandardErrorCode.COMMON_VALIDATION_ERROR,
                    "Username already exists: " + username
            );
        }
        LinkedHashSet<Long> requestedRoleIds = validator.parseRoleIds(request.roleIds());
        Map<Long, SysRoleEntity> availableRoles = validator.requireActiveRoles(requestedRoleIds);
        validator.requireRoleAssignmentPermission(currentUserId);
        validator.enforceRoleTransition(
                currentUserId,
                IdWorker.getId(),
                validator.requestIncludesSuperAdmin(availableRoles),
                false
        );
        validator.requireValidNewPassword(request.password(), username);
        validator.requireValidStatus(request.status());

        SysUserEntity user = new SysUserEntity();
        user.setUsername(username);
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setNickname(request.nickname());
        user.setEmail(request.email());
        user.setPhone(request.phone());
        user.setOrgId(organization.getId());
        user.setStatus(request.status());
        user.setRemark(request.remark());
        user.setCreatedAt(LocalDateTime.now());

        transactionTemplate.executeWithoutResult(status -> {
            userMapper.insert(user);
            roleAssignmentService.replaceUserRoles(user.getId(), requestedRoleIds);
        });
        return assembler.toDetailResponse(user);
    }

    public UserDetailResponse update(Long userId, UserUpdateRequest request) {
        var scope = validator.currentDataScope();
        Long currentUserId = scope.userId();
        SysUserEntity user = validator.requireExistingUser(userId);
        validator.requireUserInScope(scope, user);
        SysOrgEntity organization = validator.requireActiveOrganizationInScope(scope, request.orgId());
        LinkedHashSet<Long> requestedRoleIds = validator.parseRoleIds(request.roleIds());
        Map<Long, SysRoleEntity> availableRoles = validator.requireActiveRoles(requestedRoleIds);
        Set<Long> currentRoleIds = Set.copyOf(userRoleMapper.selectRoleIdsByUserId(userId));
        boolean rolesChanged = !requestedRoleIds.equals(currentRoleIds);
        if (rolesChanged) {
            validator.requireRoleAssignmentPermission(currentUserId);
        }
        validator.enforceRoleTransition(
                currentUserId,
                userId,
                validator.requestIncludesSuperAdmin(availableRoles),
                validator.targetIsSuperAdminIgnoringStatus(userId)
        );

        user.setNickname(request.nickname());
        user.setEmail(request.email());
        user.setPhone(request.phone());
        user.setOrgId(organization.getId());
        user.setRemark(request.remark());
        UpdateWrapper<SysUserEntity> update = new UpdateWrapper<>();
        update.eq("id", userId)
                .set("nickname", request.nickname())
                .set("email", request.email())
                .set("phone", request.phone())
                .set("org_id", organization.getId())
                .set("remark", request.remark());

        transactionTemplate.executeWithoutResult(status -> {
            userMapper.update(null, update);
            if (rolesChanged) {
                roleAssignmentService.replaceUserRoles(userId, requestedRoleIds);
            }
        });
        return assembler.toDetailResponse(user);
    }

    public void delete(Long userId) {
        var scope = validator.currentDataScope();
        Long currentUserId = scope.userId();
        SysUserEntity user = validator.requireExistingUser(userId);
        validator.requireUserInScope(scope, user);
        if (Objects.equals(currentUserId, userId)) {
            throw new BusinessException(
                    StandardErrorCode.COMMON_VALIDATION_ERROR,
                    "A user cannot delete their own account"
            );
        }
        if (validator.isBuiltInAdmin(user)) {
            throw new BusinessException(
                    StandardErrorCode.COMMON_VALIDATION_ERROR,
                    "Built-in admin cannot be deleted"
            );
        }
        if (validator.targetIsSuperAdminIgnoringStatus(userId)
                && !permissionService.isSuperAdmin(currentUserId)) {
            throw new BusinessException(
                    StandardErrorCode.COMMON_VALIDATION_ERROR,
                    "Only a current SUPER_ADMIN may delete a SUPER_ADMIN account"
            );
        }
        userMapper.deleteById(userId);
    }

    public void changeStatus(Long userId, UserStatusRequest request) {
        var scope = validator.currentDataScope();
        Long currentUserId = scope.userId();
        SysUserEntity user = validator.requireExistingUser(userId);
        validator.requireUserInScope(scope, user);
        validator.requireValidStatus(request.status());
        if (request.status() == 0) {
            if (Objects.equals(currentUserId, userId)) {
                throw new BusinessException(
                        StandardErrorCode.COMMON_VALIDATION_ERROR,
                        "A user cannot disable their own account"
                );
            }
            if (validator.isBuiltInAdmin(user)) {
                throw new BusinessException(
                        StandardErrorCode.COMMON_VALIDATION_ERROR,
                        "Built-in admin cannot be disabled"
                );
            }
        }
        if (validator.targetIsSuperAdminIgnoringStatus(userId)
                && !permissionService.isSuperAdmin(currentUserId)) {
            throw new BusinessException(
                    StandardErrorCode.COMMON_VALIDATION_ERROR,
                    "Only a current SUPER_ADMIN may change the status of a SUPER_ADMIN account"
            );
        }
        UpdateWrapper<SysUserEntity> update = new UpdateWrapper<>();
        update.eq("id", userId).set("status", request.status());
        userMapper.update(null, update);
    }

    public void resetPassword(Long userId, UserResetPasswordRequest request) {
        var scope = validator.currentDataScope();
        Long currentUserId = scope.userId();
        SysUserEntity user = validator.requireExistingUser(userId);
        validator.requireUserInScope(scope, user);
        validator.requireValidNewPassword(request.password(), user.getUsername());
        if (validator.isBuiltInAdmin(user) && !permissionService.isSuperAdmin(currentUserId)) {
            throw new BusinessException(
                    StandardErrorCode.COMMON_VALIDATION_ERROR,
                    "Only a current SUPER_ADMIN may reset the built-in admin password"
            );
        }
        if (validator.targetIsSuperAdminIgnoringStatus(userId)
                && !permissionService.isSuperAdmin(currentUserId)) {
            throw new BusinessException(
                    StandardErrorCode.COMMON_VALIDATION_ERROR,
                    "Only a current SUPER_ADMIN may reset a SUPER_ADMIN password"
            );
        }
        transactionTemplate.executeWithoutResult(status -> {
            UpdateWrapper<SysUserEntity> update = new UpdateWrapper<>();
            update.eq("id", userId).set("password_hash", passwordEncoder.encode(request.password()));
            int updated = userMapper.update(null, update);
            if (updated != 1) {
                throw new BusinessException(
                        StandardErrorCode.COMMON_NOT_FOUND,
                        "User does not exist: " + userId,
                        404
                );
            }
            refreshTokenMapper.revokeAllByUserId(userId, LocalDateTime.now());
        });
    }

    private Set<Long> userRoleMapperCurrentRoleIds(Long userId) {
        return Set.copyOf(userMapperCurrentRoleIds(userId));
    }

    private java.util.List<Long> userMapperCurrentRoleIds(Long userId) {
        return java.util.List.of();
    }
}
