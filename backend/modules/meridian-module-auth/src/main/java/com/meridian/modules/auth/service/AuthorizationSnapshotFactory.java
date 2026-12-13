package com.meridian.modules.auth.service;

import com.meridian.platform.security.permission.PermissionCodeValidator;
import com.meridian.platform.security.permission.PermissionProvider;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

@Service
public class AuthorizationSnapshotFactory {
    private static final Pattern ROLE_CODE_PATTERN = Pattern.compile("^[A-Z][A-Z0-9_]{1,63}$");

    private final PermissionProvider permissionProvider;

    public AuthorizationSnapshotFactory(PermissionProvider permissionProvider) {
        this.permissionProvider = permissionProvider;
    }

    public AuthorizationSnapshot create(Long userId) {
        Set<String> roleCodes = Optional.ofNullable(permissionProvider.loadRoleCodes(userId))
                .orElseGet(Set::of);
        Set<String> permissions = Optional.ofNullable(permissionProvider.loadPermissions(userId))
                .orElseGet(Set::of);
        return new AuthorizationSnapshot(roleCodes, authorityNames(roleCodes, permissions));
    }

    private Collection<String> authorityNames(Set<String> roleCodes, Set<String> permissions) {
        Set<String> authorities = new LinkedHashSet<>();
        roleCodes.stream()
                .filter(this::isValidRoleCode)
                .map(roleCode -> "ROLE_" + roleCode)
                .forEach(authorities::add);
        permissions.stream()
                .filter(PermissionCodeValidator::isValid)
                .map(permission -> "PERMISSION_" + permission)
                .forEach(authorities::add);
        return List.copyOf(authorities);
    }

    private boolean isValidRoleCode(String roleCode) {
        return roleCode != null
                && !roleCode.startsWith("ROLE_")
                && ROLE_CODE_PATTERN.matcher(roleCode).matches();
    }

    public record AuthorizationSnapshot(Set<String> roleCodes, Collection<String> authorities) {
    }
}
