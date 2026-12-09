package com.meridian.modules.system.shared.service;

import com.meridian.modules.system.shared.mapper.SysMenuMapper;
import com.meridian.modules.system.shared.mapper.SysRoleMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;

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
    void superAdminLoadsEveryEnabledPermissionWithoutRoleMenuLinks() {
        Mockito.when(menuMapper.selectAllPermissions()).thenReturn(List.of("profile:self:view"));
        Mockito.when(roleMapper.selectRoleCodes(1L)).thenReturn(List.of("SUPER_ADMIN"));

        assertThat(service.loadPermissions(1L)).containsExactly("profile:self:view");
        assertThat(service.isSuperAdmin(1L)).isTrue();
    }

    @Test
    void normalUserLoadsOnlyAuthorizedPermissions() {
        Mockito.when(roleMapper.selectRoleCodes(2L)).thenReturn(List.of("USER"));
        Mockito.when(menuMapper.selectUserPermissions(2L)).thenReturn(List.of("profile:self:view"));

        assertThat(service.loadPermissions(2L)).containsExactly("profile:self:view");
        assertThat(service.isSuperAdmin(2L)).isFalse();
    }

    @Test
    void roleCodesComeFromRoleQuery() {
        Mockito.when(roleMapper.selectRoleCodes(2L)).thenReturn(List.of("USER"));

        assertThat(service.loadRoleCodes(2L)).containsExactly("USER");
    }

    @Test
    void v3ProfileUpdatePermissionUsesAuthoritySyntax() throws IOException {
        Path migration = Path.of(
                "..",
                "..",
                "meridian-server",
                "src",
                "main",
                "resources",
                "db",
                "migration",
                "V3__init_rbac_menus.sql"
        );
        var matcher = Pattern.compile(
                "\\(4, 2, '[^']+', 3, NULL, NULL, '([^']+)'"
        ).matcher(Files.readString(migration));

        assertThat(matcher.find()).isTrue();
        assertThat(matcher.group(1)).isEqualTo("profile:self:update");
    }
}
