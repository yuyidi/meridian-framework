package com.meridian.modules.system.service;

import com.meridian.modules.system.mapper.SysMenuMapper;
import com.meridian.modules.system.mapper.SysRoleMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class SystemPermissionServiceTest {

    private SysMenuMapper menuMapper;
    private SysRoleMapper roleMapper;
    private SystemPermissionService service;

    @BeforeEach
    void setUp() {
        menuMapper = Mockito.mock(SysMenuMapper.class);
        roleMapper = Mockito.mock(SysRoleMapper.class);
        service = new SystemPermissionService(roleMapper, menuMapper);
    }

    @Test
    void superAdminLoadsEveryEnabledPermission() {
        Mockito.when(menuMapper.selectAllPermissions()).thenReturn(List.of("profile:view"));
        Mockito.when(roleMapper.selectRoleCodes(1L)).thenReturn(List.of("SUPER_ADMIN"));

        assertThat(service.loadPermissions(1L)).containsExactly("profile:view");
        assertThat(service.isSuperAdmin(1L)).isTrue();
    }

    @Test
    void normalUserLoadsOnlyAuthorizedPermissions() {
        Mockito.when(roleMapper.selectRoleCodes(2L)).thenReturn(List.of("USER"));
        Mockito.when(menuMapper.selectUserPermissions(2L)).thenReturn(List.of("profile:view"));

        assertThat(service.loadPermissions(2L)).containsExactly("profile:view");
        assertThat(service.isSuperAdmin(2L)).isFalse();
    }

    @Test
    void roleCodesComeFromRoleQuery() {
        Mockito.when(roleMapper.selectRoleCodes(2L)).thenReturn(List.of("USER"));

        assertThat(service.loadRoleCodes(2L)).containsExactly("USER");
    }
}
