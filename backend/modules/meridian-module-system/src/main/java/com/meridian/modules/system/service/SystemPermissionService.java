package com.meridian.modules.system.service;

import com.meridian.modules.system.mapper.SysMenuMapper;
import com.meridian.modules.system.mapper.SysRoleMapper;
import com.meridian.platform.security.permission.PermissionProvider;

import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;

@Service
public class SystemPermissionService implements PermissionProvider {

    private static final String SUPER_ADMIN_ROLE = "SUPER_ADMIN";

    private final SysRoleMapper roleMapper;
    private final SysMenuMapper menuMapper;

    public SystemPermissionService(SysRoleMapper roleMapper, SysMenuMapper menuMapper) {
        this.roleMapper = roleMapper;
        this.menuMapper = menuMapper;
    }

    @Override
    public Set<String> loadPermissions(Long userId) {
        if (isSuperAdmin(userId)) {
            return Set.copyOf(menuMapper.selectAllPermissions());
        }
        return Set.copyOf(menuMapper.selectUserPermissions(userId));
    }

    @Override
    public Set<String> loadRoleCodes(Long userId) {
        return Set.copyOf(roleMapper.selectRoleCodes(userId));
    }

    @Override
    public boolean isSuperAdmin(Long userId) {
        return roleMapper.selectRoleCodes(userId).contains(SUPER_ADMIN_ROLE);
    }
}
