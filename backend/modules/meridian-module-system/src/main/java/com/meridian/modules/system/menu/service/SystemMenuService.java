package com.meridian.modules.system.menu.service;
import com.meridian.modules.system.shared.service.SystemPermissionService;

import com.meridian.modules.system.shared.entity.SysMenuEntity;
import com.meridian.modules.system.shared.mapper.SysMenuMapper;
import com.meridian.modules.system.menu.model.MenuNode;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

@Service
public class SystemMenuService {

    private final SysMenuMapper menuMapper;
    private final SystemPermissionService permissionService;

    public SystemMenuService(SysMenuMapper menuMapper, SystemPermissionService permissionService) {
        this.menuMapper = menuMapper;
        this.permissionService = permissionService;
    }

    public List<MenuNode> loadFlatMenus(Long userId) {
        List<SysMenuEntity> menus = permissionService.isSuperAdmin(userId)
                ? menuMapper.selectVisibleNavigationMenus()
                : menuMapper.selectUserMenus(userId);
        return toFlatMenus(menus);
    }

    public List<MenuNode> loadMenuTree(Long userId) {
        return buildTree(loadFlatMenus(userId));
    }

    public List<MenuNode> loadAdministrationTree() {
        return buildTree(toFlatMenus(menuMapper.selectAdministrationMenus()));
    }

    private List<MenuNode> toFlatMenus(List<SysMenuEntity> menus) {
        List<MenuNode> result = menus.stream()
                .sorted(Comparator.comparing(SysMenuEntity::getSort, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(SysMenuEntity::getId, Comparator.nullsLast(Comparator.naturalOrder())))
                .map(this::toMenuNode)
                .toList();
        return List.copyOf(result);
    }

    private List<MenuNode> buildTree(List<MenuNode> flatMenus) {
        List<MenuNode> orderedMenus = new ArrayList<>(flatMenus);
        Map<String, MenuNode> nodesById = new LinkedHashMap<>();
        orderedMenus.forEach(menu -> nodesById.put(menu.id(), menu));

        List<MenuNode> roots = new ArrayList<>();
        for (MenuNode menu : orderedMenus) {
            MenuNode parent = menu.parentId() == null ? null : nodesById.get(menu.parentId());
            if (parent == null || parent == menu) {
                roots.add(menu);
            } else {
                parent.children().add(menu);
            }
        }
        return List.copyOf(roots);
    }

    private MenuNode toMenuNode(SysMenuEntity menu) {
        return new MenuNode(
                toStringId(menu.getId()),
                toStringId(menu.getParentId()),
                menu.getName(),
                menu.getType(),
                menu.getRoutePath(),
                menu.getComponentKey(),
                menu.getPermission(),
                menu.getIcon(),
                menu.getSort(),
                toBoolean(menu.getVisible()),
                new ArrayList<>()
        );
    }

    private String toStringId(Long id) {
        return id == null ? null : id.toString();
    }

    private Boolean toBoolean(Integer value) {
        return value != null && value == 1;
    }
}
