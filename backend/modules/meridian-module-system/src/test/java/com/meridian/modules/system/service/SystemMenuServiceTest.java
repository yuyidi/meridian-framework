package com.meridian.modules.system.service;

import com.meridian.modules.system.entity.SysMenuEntity;
import com.meridian.modules.system.mapper.SysMenuMapper;
import com.meridian.modules.system.model.MenuNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class SystemMenuServiceTest {

    private SysMenuMapper menuMapper;
    private SystemMenuService service;

    @BeforeEach
    void setUp() {
        menuMapper = Mockito.mock(SysMenuMapper.class);
        service = new SystemMenuService(menuMapper);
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
