package com.meridian.platform.security.permission;

import java.util.Set;

public interface PermissionProvider {
    Set<String> loadPermissions(Long userId);
    Set<String> loadRoleCodes(Long userId);
    boolean isSuperAdmin(Long userId);
}
