package com.meridian.modules.system.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.meridian.modules.system.dto.UserPageRequest;
import com.meridian.modules.system.dto.UserPageResponse;
import com.meridian.modules.system.dto.UserRolesResponse;
import com.meridian.modules.system.entity.SysRoleEntity;
import com.meridian.modules.system.entity.SysUserEntity;
import com.meridian.modules.system.mapper.SysRoleMapper;
import com.meridian.modules.system.mapper.SysUserMapper;
import com.meridian.modules.system.mapper.SysUserRoleMapper;
import com.meridian.platform.core.error.StandardErrorCode;
import com.meridian.platform.core.exception.BusinessException;
import com.meridian.platform.core.result.PageResult;
import com.meridian.platform.security.user.MeridianAuthenticationToken;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class SystemUserAdminService {
    private static final String SUPER_ADMIN_ROLE_CODE = "SUPER_ADMIN";

    private final SysUserMapper userMapper;
    private final SysRoleMapper roleMapper;
    private final SysUserRoleMapper userRoleMapper;
    private final SystemPermissionService permissionService;
    private final TransactionTemplate transactionTemplate;

    public SystemUserAdminService(
            SysUserMapper userMapper,
            SysRoleMapper roleMapper,
            SysUserRoleMapper userRoleMapper,
            SystemPermissionService permissionService,
            TransactionTemplate transactionTemplate
    ) {
        this.userMapper = userMapper;
        this.roleMapper = roleMapper;
        this.userRoleMapper = userRoleMapper;
        this.permissionService = permissionService;
        this.transactionTemplate = transactionTemplate;
    }

    public PageResult<UserPageResponse> pageUsers(UserPageRequest request) {
        String keyword = normalizeKeyword(request.keyword());
        Page<SysUserEntity> page = new Page<>(request.normalizedPage(), request.normalizedSize());
        IPage<SysUserEntity> result = userMapper.selectAdministrationUsers(
                page,
                keyword,
                request.status()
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
        requireActiveUser(userId);
        List<String> roleIds = userRoleMapper.selectRoleIdsByUserId(userId).stream()
                .map(String::valueOf)
                .toList();
        return new UserRolesResponse(String.valueOf(userId), roleIds);
    }

    public void assignUserRoles(Long userId, Set<Long> roleIds) {
        Long currentUserId = currentUserId();
        LinkedHashSet<Long> requestedRoleIds = normalizeRoleIds(roleIds);
        requireActiveUser(userId);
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
