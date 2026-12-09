package com.meridian.modules.system.user.service;
import com.meridian.modules.system.datascope.service.DataScopeGuard;
import com.meridian.modules.system.datascope.service.DataScopeResolver;
import com.meridian.modules.system.shared.service.SystemPermissionService;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.meridian.modules.system.user.dto.UserCreateRequest;
import com.meridian.modules.system.user.dto.UserDetailResponse;
import com.meridian.modules.system.user.dto.UserPageRequest;
import com.meridian.modules.system.user.dto.UserPageResponse;
import com.meridian.modules.system.user.dto.UserResetPasswordRequest;
import com.meridian.modules.system.user.dto.UserRolesResponse;
import com.meridian.modules.system.user.dto.UserStatusRequest;
import com.meridian.modules.system.user.dto.UserUpdateRequest;
import com.meridian.modules.system.shared.entity.SysOrgEntity;
import com.meridian.modules.system.shared.entity.SysRoleEntity;
import com.meridian.modules.system.shared.entity.SysUserEntity;
import com.meridian.modules.system.profile.mapper.ProfileRefreshTokenMapper;
import com.meridian.modules.system.shared.mapper.SysOrgMapper;
import com.meridian.modules.system.shared.mapper.SysRoleMapper;
import com.meridian.modules.system.shared.mapper.SysUserMapper;
import com.meridian.modules.system.user.mapper.SysUserRoleMapper;
import com.meridian.modules.system.shared.model.DataScopeContext;
import com.meridian.platform.core.error.StandardErrorCode;
import com.meridian.platform.core.exception.BusinessException;
import com.meridian.platform.core.result.PageResult;
import com.meridian.platform.security.user.MeridianAuthenticationToken;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class SystemUserAdminService {
    private static final String SUPER_ADMIN_ROLE_CODE = "SUPER_ADMIN";
    private static final String ASSIGN_ROLE_PERMISSION = "system:user:assign-role";
    private final String builtInAdminUsername;
    private final SysUserMapper userMapper;
    private final SysRoleMapper roleMapper;
    private final SysUserRoleMapper userRoleMapper;
    private final SystemPermissionService permissionService;
    private final DataScopeResolver dataScopeResolver;
    private final DataScopeGuard dataScopeGuard;
    private final SysOrgMapper orgMapper;
    private final PasswordEncoder passwordEncoder;
    private final TransactionTemplate transactionTemplate;
    private final ProfileRefreshTokenMapper refreshTokenMapper;

    public SystemUserAdminService(
            SysUserMapper userMapper,
            SysRoleMapper roleMapper,
            SysUserRoleMapper userRoleMapper,
            SystemPermissionService permissionService,
            DataScopeResolver dataScopeResolver,
            DataScopeGuard dataScopeGuard,
            SysOrgMapper orgMapper,
            PasswordEncoder passwordEncoder,
            @Value("${meridian.security.initial-admin.username:admin}") String builtInAdminUsername,
            TransactionTemplate transactionTemplate,
            ProfileRefreshTokenMapper refreshTokenMapper
    ) {
        this.userMapper = userMapper;
        this.roleMapper = roleMapper;
        this.userRoleMapper = userRoleMapper;
        this.permissionService = permissionService;
        this.dataScopeResolver = dataScopeResolver;
        this.dataScopeGuard = dataScopeGuard;
        this.orgMapper = orgMapper;
        this.passwordEncoder = passwordEncoder;
        this.builtInAdminUsername = builtInAdminUsername == null || builtInAdminUsername.isBlank()
                ? "admin"
                : builtInAdminUsername;
        this.transactionTemplate = transactionTemplate;
        this.refreshTokenMapper = refreshTokenMapper;
    }

    public UserDetailResponse detail(Long userId) {
        DataScopeContext scope = currentDataScope();
        SysUserEntity user = requireExistingUser(userId);
        requireUserInScope(scope, user);
        return toUserDetailResponse(user);
    }

    public UserDetailResponse create(UserCreateRequest request) {
        DataScopeContext scope = currentDataScope();
        Long currentUserId = scope.userId();
        Long orgId = parseId(request.orgId(), "Organization ID");
        SysOrgEntity organization = orgMapper.selectById(orgId);
        dataScopeGuard.requireOrganizationInScope(scope, organization);
        requireActiveOrg(organization, orgId);
        String username = request.username();
        if (userMapper.countDuplicateUsername(username, null) > 0) {
            throw new BusinessException(
                    StandardErrorCode.COMMON_VALIDATION_ERROR,
                    "Username already exists: " + username
            );
        }
        LinkedHashSet<Long> requestedRoleIds = normalizeRoleIds(parseRoleIds(request.roleIds()));
        Map<Long, SysRoleEntity> availableRoles = requireActiveRoles(requestedRoleIds);
        requireRoleAssignmentPermission(currentUserId);
        enforceRoleTransition(currentUserId, IdWorker.getId(), requestIncludesSuperAdmin(availableRoles), false);
        requireValidNewPassword(request.password(), username);
        requireValidStatus(request.status());

        SysUserEntity user = new SysUserEntity();
        user.setUsername(username);
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setNickname(request.nickname());
        user.setEmail(request.email());
        user.setPhone(request.phone());
        user.setOrgId(orgId);
        user.setStatus(request.status());
        user.setRemark(request.remark());
        user.setCreatedAt(LocalDateTime.now());

        transactionTemplate.executeWithoutResult(status -> {
            userMapper.insert(user);
            replaceUserRoles(user.getId(), requestedRoleIds);
        });
        return toUserDetailResponse(user);
    }

    public UserDetailResponse update(Long userId, UserUpdateRequest request) {
        DataScopeContext scope = currentDataScope();
        Long currentUserId = scope.userId();
        SysUserEntity user = requireExistingUser(userId);
        requireUserInScope(scope, user);
        Long orgId = parseId(request.orgId(), "Organization ID");
        SysOrgEntity organization = orgMapper.selectById(orgId);
        dataScopeGuard.requireOrganizationInScope(scope, organization);
        requireActiveOrg(organization, orgId);
        LinkedHashSet<Long> requestedRoleIds = normalizeRoleIds(parseRoleIds(request.roleIds()));
        Map<Long, SysRoleEntity> availableRoles = requireActiveRoles(requestedRoleIds);
        Set<Long> currentRoleIds = Set.copyOf(userRoleMapper.selectRoleIdsByUserId(userId));
        boolean rolesChanged = !requestedRoleIds.equals(currentRoleIds);
        if (rolesChanged) {
            requireRoleAssignmentPermission(currentUserId);
        }
        enforceRoleTransition(
                currentUserId,
                userId,
                requestIncludesSuperAdmin(availableRoles),
                targetIsSuperAdminIgnoringStatus(userId)
        );

        user.setNickname(request.nickname());
        user.setEmail(request.email());
        user.setPhone(request.phone());
        user.setOrgId(orgId);
        user.setRemark(request.remark());
        UpdateWrapper<SysUserEntity> update = new UpdateWrapper<>();
        update.eq("id", userId)
                .set("nickname", request.nickname())
                .set("email", request.email())
                .set("phone", request.phone())
                .set("org_id", orgId)
                .set("remark", request.remark());

        transactionTemplate.executeWithoutResult(status -> {
            userMapper.update(null, update);
            if (rolesChanged) {
                replaceUserRoles(userId, requestedRoleIds);
            }
        });
        return toUserDetailResponse(user);
    }

    public void delete(Long userId) {
        DataScopeContext scope = currentDataScope();
        Long currentUserId = scope.userId();
        SysUserEntity user = requireExistingUser(userId);
        requireUserInScope(scope, user);
        if (Objects.equals(currentUserId, userId)) {
            throw new BusinessException(StandardErrorCode.COMMON_VALIDATION_ERROR, "A user cannot delete their own account");
        }
        if (isBuiltInAdmin(user)) {
            throw new BusinessException(StandardErrorCode.COMMON_VALIDATION_ERROR, "Built-in admin cannot be deleted");
        }
        if (targetIsSuperAdminIgnoringStatus(userId) && !permissionService.isSuperAdmin(currentUserId)) {
            throw new BusinessException(
                    StandardErrorCode.COMMON_VALIDATION_ERROR,
                    "Only a current SUPER_ADMIN may delete a SUPER_ADMIN account"
            );
        }
        userMapper.deleteById(userId);
    }

    public void changeStatus(Long userId, UserStatusRequest request) {
        DataScopeContext scope = currentDataScope();
        Long currentUserId = scope.userId();
        SysUserEntity user = requireExistingUser(userId);
        requireUserInScope(scope, user);
        requireValidStatus(request.status());
        if (request.status() == 0) {
            if (Objects.equals(currentUserId, userId)) {
                throw new BusinessException(StandardErrorCode.COMMON_VALIDATION_ERROR, "A user cannot disable their own account");
            }
            if (isBuiltInAdmin(user)) {
                throw new BusinessException(
                        StandardErrorCode.COMMON_VALIDATION_ERROR,
                        "Built-in admin cannot be disabled"
                );
            }
        }
        boolean targetIsSuperAdmin = targetIsSuperAdminIgnoringStatus(userId);
        if (targetIsSuperAdmin && !permissionService.isSuperAdmin(currentUserId)) {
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
        DataScopeContext scope = currentDataScope();
        Long currentUserId = scope.userId();
        SysUserEntity user = requireExistingUser(userId);
        requireUserInScope(scope, user);
        requireValidNewPassword(request.password(), user.getUsername());
        if (isBuiltInAdmin(user) && !permissionService.isSuperAdmin(currentUserId)) {
            throw new BusinessException(
                    StandardErrorCode.COMMON_VALIDATION_ERROR,
                    "Only a current SUPER_ADMIN may reset the built-in admin password"
            );
        }
        if (targetIsSuperAdminIgnoringStatus(userId) && !permissionService.isSuperAdmin(currentUserId)) {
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

    public PageResult<UserPageResponse> pageUsers(UserPageRequest request) {
        DataScopeContext scope = currentDataScope();
        String keyword = normalizeKeyword(request.keyword());
        Page<SysUserEntity> page = new Page<>(request.normalizedPage(), request.normalizedSize());
        IPage<SysUserEntity> result = userMapper.selectAdministrationUsers(
                page,
                keyword,
                request.status(),
                scope
        );
        List<UserPageResponse> responses = result.getRecords().stream()
                .map(this::toUserPageResponse)
                .toList();
        return PageResult.of(
                responses,
                result.getTotal(),
                (int) result.getCurrent(),
                (int) result.getSize()
        );
    }

    public UserRolesResponse getUserRoles(Long userId) {
        DataScopeContext scope = currentDataScope();
        SysUserEntity targetUser = requireActiveUser(userId);
        requireUserInScope(scope, targetUser);
        List<String> roleIds = userRoleMapper.selectRoleIdsByUserId(userId).stream()
                .map(String::valueOf)
                .toList();
        return new UserRolesResponse(String.valueOf(userId), roleIds);
    }

    public void assignUserRoles(Long userId, Set<Long> roleIds) {
        DataScopeContext scope = currentDataScope();
        Long currentUserId = scope.userId();
        LinkedHashSet<Long> requestedRoleIds = normalizeRoleIds(roleIds);
        SysUserEntity targetUser = requireActiveUser(userId);
        requireUserInScope(scope, targetUser);
        Map<Long, SysRoleEntity> availableRoles = requireActiveRoles(requestedRoleIds);

        boolean requestIncludesSuperAdmin = availableRoles.values().stream()
                .anyMatch(role -> SUPER_ADMIN_ROLE_CODE.equals(role.getCode()));
        boolean targetCurrentlyIsSuperAdmin = permissionService.isSuperAdmin(userId);
        boolean currentUserIsSuperAdmin = permissionService.isSuperAdmin(currentUserId);

        if ((requestIncludesSuperAdmin || targetCurrentlyIsSuperAdmin) && !currentUserIsSuperAdmin) {
            throw new BusinessException(
                    StandardErrorCode.COMMON_VALIDATION_ERROR,
                    "Only a current SUPER_ADMIN may grant or remove the SUPER_ADMIN role"
            );
        }
        if (Objects.equals(currentUserId, userId) && currentUserIsSuperAdmin && !requestIncludesSuperAdmin) {
            throw new BusinessException(
                    StandardErrorCode.COMMON_VALIDATION_ERROR,
                    "A user cannot remove their own SUPER_ADMIN role"
            );
        }

        transactionTemplate.executeWithoutResult(status -> replaceUserRoles(userId, requestedRoleIds));
    }

    private boolean targetIsSuperAdminIgnoringStatus(Long userId) {
        return roleMapper.selectRoleCodesIgnoringUserStatus(userId).stream()
                .anyMatch(SUPER_ADMIN_ROLE_CODE::equals);
    }

    private void enforceRoleTransition(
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

    private boolean requestIncludesSuperAdmin(Map<Long, SysRoleEntity> roles) {
        return roles.values().stream().anyMatch(role -> SUPER_ADMIN_ROLE_CODE.equals(role.getCode()));
    }

    private SysUserEntity requireExistingUser(Long userId) {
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

    private void requireActiveOrg(SysOrgEntity organization, Long orgId) {
        if (organization == null
                || !Objects.equals(organization.getDeleted(), 0)
                || !Objects.equals(organization.getStatus(), 1)) {
            throw new BusinessException(
                    StandardErrorCode.COMMON_NOT_FOUND,
                    "Organization does not exist or is unavailable: " + orgId,
                    404
            );
        }
    }

    private boolean isBuiltInAdmin(SysUserEntity user) {
        return builtInAdminUsername.equals(user.getUsername());
    }

    private void requireValidStatus(Integer status) {
        if (status == null || (status != 0 && status != 1)) {
            throw new BusinessException(StandardErrorCode.COMMON_VALIDATION_ERROR, "Status must be 0 or 1");
        }
    }

    private void requireValidNewPassword(String password, String username) {
        if (password == null || password.length() < 8 || password.length() > 72) {
            throw new BusinessException(
                    StandardErrorCode.COMMON_VALIDATION_ERROR,
                    "Password must be between 8 and 72 characters"
            );
        }
        if (password.equals(username)) {
            throw new BusinessException(StandardErrorCode.COMMON_VALIDATION_ERROR, "Password must differ from username");
        }
    }

    private LinkedHashSet<Long> parseRoleIds(Set<String> roleIds) {
        LinkedHashSet<Long> parsedRoleIds = new LinkedHashSet<>();
        for (String roleId : roleIds) {
            parsedRoleIds.add(parseId(roleId, "Role ID"));
        }
        return parsedRoleIds;
    }

    private Long parseId(String value, String label) {
        try {
            return Long.valueOf(value);
        } catch (NumberFormatException exception) {
            throw new BusinessException(StandardErrorCode.COMMON_VALIDATION_ERROR, label + " must be a valid numeric string: " + value);
        }
    }

    private void replaceUserRoles(Long userId, Set<Long> roleIds) {
        userRoleMapper.deleteByUserId(userId);
        for (Long roleId : roleIds) {
            userRoleMapper.insertAssignedRole(IdWorker.getId(), userId, roleId);
        }
    }

    private SysUserEntity requireActiveUser(Long userId) {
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

    private void requireUserInScope(DataScopeContext scope, SysUserEntity user) {
        SysOrgEntity targetOrganization = user.getOrgId() == null
                ? null
                : orgMapper.selectById(user.getOrgId());
        dataScopeGuard.requireUserInScope(scope, user, targetOrganization);
    }

    private DataScopeContext currentDataScope() {
        return dataScopeResolver.resolve(currentUserId());
    }

    private Map<Long, SysRoleEntity> requireActiveRoles(Set<Long> requestedRoleIds) {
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

    private void requireRoleAssignmentPermission(Long currentUserId) {
        Set<String> permissions = permissionService.loadPermissions(currentUserId);
        if (permissions == null || !permissions.contains(ASSIGN_ROLE_PERMISSION)) {
            throw new BusinessException(
                    StandardErrorCode.AUTH_FORBIDDEN,
                    "Permission denied",
                    403
            );
        }
    }

    private LinkedHashSet<Long> normalizeRoleIds(Set<Long> roleIds) {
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

    private String normalizeKeyword(String keyword) {
        if (keyword == null) {
            return null;
        }
        String normalized = keyword.trim();
        return normalized.isEmpty() ? null : normalized;
    }

    private String requireOrgName(Long orgId) {
        SysOrgEntity org = orgMapper.selectById(orgId);
        return org != null && Objects.equals(org.getStatus(), 1) ? org.getName() : null;
    }

    private List<String> toRoleNames(Set<Long> roleIds) {
        if (roleIds.isEmpty()) {
            return List.of();
        }
        return roleMapper.selectActiveRolesByIds(roleIds).stream().map(SysRoleEntity::getName).toList();
    }

    private UserDetailResponse toUserDetailResponse(SysUserEntity user) {
        List<String> roleIds = userRoleMapper.selectRoleIdsByUserId(user.getId()).stream()
                .map(String::valueOf)
                .toList();
        LinkedHashSet<Long> roleIdsAsLongs = roleIds.stream()
                .map(Long::valueOf)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        return new UserDetailResponse(
                String.valueOf(user.getId()),
                user.getUsername(),
                user.getNickname(),
                maskEmail(user.getEmail()),
                maskPhone(user.getPhone()),
                user.getOrgId() == null ? null : String.valueOf(user.getOrgId()),
                user.getOrgId() == null ? null : requireOrgName(user.getOrgId()),
                user.getStatus(),
                roleIds,
                toRoleNames(roleIdsAsLongs),
                user.getLastLoginAt(),
                user.getCreatedAt(),
                user.getRemark()
        );
    }

    private UserPageResponse toUserPageResponse(SysUserEntity user) {
        return new UserPageResponse(
                String.valueOf(user.getId()),
                user.getUsername(),
                user.getNickname(),
                maskEmail(user.getEmail()),
                maskPhone(user.getPhone()),
                user.getOrgId() == null ? null : String.valueOf(user.getOrgId()),
                user.getStatus(),
                user.getCreatedAt()
        );
    }

    private String maskEmail(String email) {
        if (email == null) {
            return null;
        }
        int domainDelimiter = email.lastIndexOf('@');
        if (domainDelimiter <= 0) {
            return "***";
        }
        return email.charAt(0) + "***" + email.substring(domainDelimiter);
    }

    private String maskPhone(String phone) {
        if (phone == null) {
            return null;
        }
        long digitCount = phone.chars().filter(Character::isDigit).count();
        if (digitCount < 8) {
            return phone.charAt(0) + "*".repeat(Math.max(0, phone.length() - 1));
        }

        StringBuilder masked = new StringBuilder();
        int digitPosition = 0;
        int digitsToMask = (int) digitCount - 7;
        for (int index = 0; index < phone.length(); index++) {
            char character = phone.charAt(index);
            if (!Character.isDigit(character)) {
                continue;
            }
            if (digitPosition < 3 || digitPosition >= 3 + digitsToMask) {
                masked.append(character);
            } else {
                masked.append('*');
            }
            digitPosition++;
        }
        return masked.toString();
    }

    private BusinessException invalidRole(Long roleId) {
        return new BusinessException(
                StandardErrorCode.COMMON_VALIDATION_ERROR,
                "Role does not exist, is disabled, or is deleted: " + roleId
        );
    }
}
