package com.meridian.modules.system.menu.service;
import com.meridian.modules.system.shared.service.SystemPermissionService;

import com.meridian.modules.system.shared.entity.SysMenuEntity;
import com.meridian.modules.system.shared.mapper.SysMenuMapper;
import com.meridian.modules.system.menu.model.MenuNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class SystemMenuServiceTest {

    private SysMenuMapper menuMapper;
    private SystemPermissionService permissionService;
    private SystemMenuService service;

    @BeforeEach
    void setUp() {
        menuMapper = Mockito.mock(SysMenuMapper.class);
        permissionService = Mockito.mock(SystemPermissionService.class);
        service = new SystemMenuService(menuMapper, permissionService);
        Mockito.when(permissionService.isSuperAdmin(Mockito.anyLong())).thenReturn(false);
    }

    @Test
    void flatMenusBecomeSortedTree() {
        SysMenuEntity parent = menu(1L, null, "父级", 1, "/system", "system/index", 2);
        SysMenuEntity child = menu(2L, 1L, "用户", 2, "/system/users", "system/users/index", 2);
        SysMenuEntity first = menu(3L, 1L, "组织", 2, "/system/orgs", "system/orgs/index", 1);
        Mockito.when(menuMapper.selectUserMenus(1L)).thenReturn(List.of(parent, child, first));

        List<MenuNode> tree = service.loadMenuTree(1L);

        assertThat(tree).hasSize(1);
        assertThat(tree.get(0).id()).isEqualTo("1");
        assertThat(tree.get(0).children()).extracting(MenuNode::id).containsExactly("3", "2");
    }

    @Test
    void menuNodesCarryPersistedNullablePermissions() {
        SysMenuEntity parent = menu(100L, null, "系统管理", 1, "/system", null, 100);
        SysMenuEntity users = menu(101L, 100L, "用户管理", 2, "/system/users", "system/users/index", 101);
        parent.setPermission(null);
        users.setPermission("system:user:list");
        Mockito.when(menuMapper.selectUserMenus(1L)).thenReturn(List.of(parent, users));

        List<MenuNode> tree = service.loadMenuTree(1L);

        assertThat(tree.get(0).permission()).isNull();
        assertThat(tree.get(0).children().get(0).permission()).isEqualTo("system:user:list");
    }

    @Test
    void superAdminLoadsAllVisibleNavigationMenusWithoutRoleMenuLinks() {
        Mockito.when(permissionService.isSuperAdmin(1L)).thenReturn(true);
        SysMenuEntity directory = menu(100L, null, "系统管理", 1, "/system", null, 100);
        SysMenuEntity users = menu(101L, 100L, "用户管理", 2, "/system/users", "system/users/index", 101);
        SysMenuEntity button = menu(110L, 101L, "创建用户", 3, null, null, 110);
        Mockito.when(menuMapper.selectVisibleNavigationMenus())
                .thenReturn(List.of(directory, users, button));

        List<MenuNode> tree = service.loadMenuTree(1L);

        assertThat(tree).hasSize(1);
        assertThat(tree.get(0).id()).isEqualTo("100");
        assertThat(tree.get(0).children()).extracting(MenuNode::id).containsExactly("101");
        assertThat(tree.get(0).children().get(0).children()).extracting(MenuNode::id).containsExactly("110");
        Mockito.verify(menuMapper, Mockito.never()).selectUserMenus(Mockito.anyLong());
    }

    @Test
    void normalUserStillLoadsMenusFromRoleMenuLinks() {
        SysMenuEntity workbench = menu(1L, null, "工作台", 2, "/", "dashboard/workbench", 1);
        Mockito.when(menuMapper.selectUserMenus(2L)).thenReturn(List.of(workbench));

        List<MenuNode> tree = service.loadMenuTree(2L);

        assertThat(tree).extracting(MenuNode::id).containsExactly("1");
        Mockito.verify(menuMapper).selectUserMenus(2L);
        Mockito.verify(menuMapper, Mockito.never()).selectVisibleNavigationMenus();
    }

    @Test
    void administrationTreeIncludesDirectoriesMenusInvisibleRecordsAndButtons() {
        SysMenuEntity directory = menu(100L, null, "系统管理", 1, "/system", null, 100);
        SysMenuEntity menu = menu(101L, 100L, "用户管理", 2, "/system/users", "system/users/index", 101);
        SysMenuEntity invisibleMenu = invisible(menu(104L, 100L, "组织管理", 2, "/system/orgs", "system/orgs/index", 104));
        SysMenuEntity button = menu(140L, 104L, "创建组织", 3, null, null, 140);
        Mockito.when(menuMapper.selectAdministrationMenus())
                .thenReturn(List.of(directory, menu, invisibleMenu, button));

        List<MenuNode> tree = service.loadAdministrationTree();

        assertThat(tree).extracting(MenuNode::id).containsExactly("100");
        assertThat(tree.get(0).children()).extracting(MenuNode::id).containsExactly("101", "104");
        assertThat(tree.get(0).children().get(1).visible()).isFalse();
        assertThat(tree.get(0).children().get(1).children())
                .extracting(MenuNode::id)
                .containsExactly("140");
    }

    @Test
    void numericIdBreaksSortTiesBeforeStringConversion() {
        SysMenuEntity parent = menu(1L, null, "父级", 1, "/system", "system/index", 2);
        SysMenuEntity laterNumericId = menu(10L, 1L, "字典", 2, "/system/dicts", "system/dicts/index", 1);
        SysMenuEntity earlierNumericId = menu(9L, 1L, "组织", 2, "/system/orgs", "system/orgs/index", 1);
        Mockito.when(menuMapper.selectUserMenus(1L))
                .thenReturn(List.of(parent, laterNumericId, earlierNumericId));

        List<MenuNode> tree = service.loadMenuTree(1L);

        assertThat(tree.get(0).children())
                .extracting(MenuNode::id)
                .containsExactly("9", "10");
    }

    private SysMenuEntity invisible(SysMenuEntity entity) {
        entity.setVisible(0);
        return entity;
    }

    private SysMenuEntity menu(
            Long id,
            Long parentId,
            String name,
            Integer type,
            String routePath,
            String componentKey,
            Integer sort
    ) {
        SysMenuEntity entity = new SysMenuEntity();
        entity.setId(id);
        entity.setParentId(parentId);
        entity.setName(name);
        entity.setType(type);
        entity.setRoutePath(routePath);
        entity.setComponentKey(componentKey);
        entity.setVisible(1);
        entity.setSort(sort);
        return entity;
    }
}
