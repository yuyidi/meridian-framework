package com.meridian.modules.system.user.service;

import com.meridian.modules.system.datascope.service.DataScopeGuard;
import com.meridian.modules.system.datascope.service.DataScopeResolver;
import com.meridian.modules.system.shared.entity.SysOrgEntity;
import com.meridian.modules.system.shared.entity.SysRoleEntity;
import com.meridian.modules.system.shared.entity.SysUserEntity;
import com.meridian.modules.system.shared.mapper.SysOrgMapper;
import com.meridian.modules.system.shared.mapper.SysRoleMapper;
import com.meridian.modules.system.shared.mapper.SysUserMapper;
import com.meridian.modules.system.shared.model.DataScopeContext;
import com.meridian.modules.system.shared.service.SystemPermissionService;
import com.meridian.platform.core.error.StandardErrorCode;
import com.meridian.platform.core.exception.BusinessException;
import com.meridian.platform.security.user.MeridianAuthenticationToken;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class UserAdminValidator {
    private static final String SUPER_ADMIN_ROLE_CODE = "SUPER_ADMIN";
    private static final String ASSIGN_ROLE_PERMISSION = "system:user:assign-role";

    private final String builtInAdminUsername;
    private final SysUserMapper userMapper;
    private final SysRoleMapper roleMapper;
    private final SysOrgMapper orgMapper;
    private final SystemPermissionService permissionService;
    private final DataScopeResolver dataScopeResolver;
    private final DataScopeGuard dataScopeGuard;

    public UserAdminValidator(
            SysUserMapper userMapper,
            SysRoleMapper roleMapper,
            SysOrgMapper orgMapper,
            DataScopeResolver dataScopeResolver,
            DataScopeGuard dataScopeGuard,
            SystemPermissionService permissionService,
            @Value("${meridian.security.initial-admin.username:admin}") String builtInAdminUsername
    ) {
        this.userMapper = userMapper;
        this.roleMapper = roleMapper;
        this.orgMapper = orgMapper;
        this.dataScopeResolver = dataScopeResolver;
        this.dataScopeGuard = dataScopeGuard;
        this.permissionService = permissionService;
        this.builtInAdminUsername = builtInAdminUsername == null || builtInAdminUsername.isBlank()
                ? "admin"
                : builtInAdminUsername;
    }

    public DataScopeContext currentDataScope() {
        return dataScopeResolver.resolve(currentUserId());
    }

    public SysUserEntity requireExistingUser(Long userId) {
        SysUserEntity user = userMapper.selectAnyStatusById(userId);
        if (user == null || !Objects.equals(user.getDeleted(), 0)) {
            throw new BusinessException(
                    StandardErrorCode.COMMON_NOT_FOUND,
                    "User does not exist or is unavailable: " + userId,
                    404
            );
        }
        return user;
    }

    public SysUserEntity requireActiveUser(Long userId) {
        SysUserEntity user = userMapper.selectById(userId);
        if (user == null || !isActiveUser(user)) {
            throw new BusinessException(
                    StandardErrorCode.COMMON_NOT_FOUND,
                    "User does not exist or is unavailable: " + userId,
                    404
            );
        }
        return user;
    }

    public void requireUserInScope(DataScopeContext scope, SysUserEntity user) {
        SysOrgEntity targetOrganization = user.getOrgId() == null
                ? null
                : orgMapper.selectById(user.getOrgId());
        dataScopeGuard.requireUserInScope(scope, user, targetOrganization);
    }

    public SysOrgEntity requireActiveOrganizationInScope(
            DataScopeContext scope,
            String organizationId
    ) {
        Long orgId = parseId(organizationId, "Organization ID");
        SysOrgEntity organization = orgMapper.selectById(orgId);
        dataScopeGuard.requireOrganizationInScope(scope, organization);
        if (organization == null
                || !Objects.equals(organization.getDeleted(), 0)
                || !Objects.equals(organization.getStatus(), 1)) {
            throw new BusinessException(
                    StandardErrorCode.COMMON_NOT_FOUND,
                    "Organization does not exist or is unavailable: " + orgId,
                    404
            );
        }
        return organization;
    }

    public LinkedHashSet<Long> parseRoleIds(Set<String> roleIds) {
        LinkedHashSet<Long> parsedRoleIds = new LinkedHashSet<>();
        for (String roleId : roleIds) {
            parsedRoleIds.add(parseId(roleId, "Role ID"));
        }
        return parsedRoleIds;
    }

    public Long parseId(String value, String label) {
        try {
            return Long.valueOf(value);
        } catch (NumberFormatException exception) {
            throw new BusinessException(
                    StandardErrorCode.COMMON_VALIDATION_ERROR,
                    label + " must be a valid numeric string: " + value
            );
        }
    }

    public LinkedHashSet<Long> normalizeRoleIds(Set<Long> roleIds) {
        if (roleIds == null || roleIds.isEmpty()) {
            throw new BusinessException(
                    StandardErrorCode.COMMON_VALIDATION_ERROR,
                    "At least one role ID is required"
            );
        }
        if (roleIds.stream().anyMatch(Objects::isNull)) {
            throw invalidRole(null);
        }
        return roleIds.stream()
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    public Map<Long, SysRoleEntity> requireActiveRoles(Set<Long> requestedRoleIds) {
        List<SysRoleEntity> roles = roleMapper.selectActiveRolesByIds(requestedRoleIds);
        Map<Long, SysRoleEntity> rolesById = roles.stream()
                .filter(this::isActiveRole)
                .collect(Collectors.toMap(
                        SysRoleEntity::getId,
                        Function.identity(),
                        (left, right) -> left,
                        LinkedHashMap::new
                ));
        for (Long roleId : requestedRoleIds) {
            if (!rolesById.containsKey(roleId)) {
                throw invalidRole(roleId);
            }
        }
        return rolesById;
    }

    public void requireRoleAssignmentPermission(Long currentUserId) {
        Set<String> permissions = permissionService.loadPermissions(currentUserId);
        if (permissions == null || !permissions.contains(ASSIGN_ROLE_PERMISSION)) {
            throw new BusinessException(
                    StandardErrorCode.AUTH_FORBIDDEN,
                    "Permission denied",
                    403
            );
        }
    }

    public void enforceRoleTransition(
            Long currentUserId,
            Long targetUserId,
            boolean requestIncludesSuperAdmin,
            boolean targetCurrentlyIsSuperAdmin
    ) {
        boolean currentUserIsSuperAdmin = permissionService.isSuperAdmin(currentUserId);
        if ((requestIncludesSuperAdmin || targetCurrentlyIsSuperAdmin) && !currentUserIsSuperAdmin) {
            throw new BusinessException(
                    StandardErrorCode.COMMON_VALIDATION_ERROR,
                    "Only a current SUPER_ADMIN may grant or remove the SUPER_ADMIN role"
            );
        }
        if (Objects.equals(currentUserId, targetUserId)
                && currentUserIsSuperAdmin
                && targetCurrentlyIsSuperAdmin
                && !requestIncludesSuperAdmin) {
            throw new BusinessException(
                    StandardErrorCode.COMMON_VALIDATION_ERROR,
                    "A user cannot remove their own SUPER_ADMIN role"
            );
        }
    }

    public boolean requestIncludesSuperAdmin(Map<Long, SysRoleEntity> roles) {
        return roles.values().stream()
                .anyMatch(role -> SUPER_ADMIN_ROLE_CODE.equals(role.getCode()));
    }

    public boolean targetIsSuperAdminIgnoringStatus(Long userId) {
        return roleMapper.selectRoleCodesIgnoringUserStatus(userId).stream()
                .anyMatch(SUPER_ADMIN_ROLE_CODE::equals);
    }

    public boolean isBuiltInAdmin(SysUserEntity user) {
        return builtInAdminUsername.equals(user.getUsername());
    }

    public void requireValidStatus(Integer status) {
        if (status == null || (status != 0 && status != 1)) {
            throw new BusinessException(StandardErrorCode.COMMON_VALIDATION_ERROR, "Status must be 0 or 1");
        }
    }

    public void requireValidNewPassword(String password, String username) {
        if (password == null || password.length() < 8 || password.length() > 72) {
            throw new BusinessException(
                    StandardErrorCode.COMMON_VALIDATION_ERROR,
                    "Password must be between 8 and 72 characters"
            );
        }
        if (password.equals(username)) {
            throw new BusinessException(
                    StandardErrorCode.COMMON_VALIDATION_ERROR,
                    "Password must differ from username"
            );
        }
    }


    private boolean isActiveUser(SysUserEntity user) {
        return user != null
                && Objects.equals(user.getDeleted(), 0)
                && Objects.equals(user.getStatus(), 1);
    }

    private boolean isActiveRole(SysRoleEntity role) {
        return role != null
                && role.getId() != null
                && Objects.equals(role.getDeleted(), 0)
                && Objects.equals(role.getStatus(), 1);
    }

    private Long currentUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (!(authentication instanceof MeridianAuthenticationToken token) || !authentication.isAuthenticated()) {
            throw new BusinessException(
                    StandardErrorCode.AUTH_UNAUTHORIZED,
                    "Authentication required",
                    401
            );
        }
        return token.getPrincipal().userId();
    }

    private BusinessException invalidRole(Long roleId) {
        return new BusinessException(
                StandardErrorCode.COMMON_VALIDATION_ERROR,
                "Role does not exist, is disabled, or is deleted: " + roleId
        );
    }
}
