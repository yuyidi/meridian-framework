package com.meridian.modules.system.service;

import com.meridian.modules.system.entity.SysMenuEntity;
import com.meridian.modules.system.mapper.SysMenuMapper;
import com.meridian.modules.system.model.MenuNode;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

@Service
public class SystemMenuService {

    private final SysMenuMapper menuMapper;

    public SystemMenuService(SysMenuMapper menuMapper) {
        this.menuMapper = menuMapper;
    }

    public List<MenuNode> loadFlatMenus(Long userId) {
        List<MenuNode> menus = menuMapper.selectUserMenus(userId).stream()
                .sorted(Comparator.comparing(SysMenuEntity::getSort, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(SysMenuEntity::getId, Comparator.nullsLast(Comparator.naturalOrder())))
                .map(this::toMenuNode)
                .toList();
        return List.copyOf(menus);
    }

    public List<MenuNode> loadMenuTree(Long userId) {
        List<MenuNode> flatMenus = new ArrayList<>(loadFlatMenus(userId));
        Map<String, MenuNode> nodesById = new LinkedHashMap<>();
        flatMenus.forEach(menu -> nodesById.put(menu.id(), menu));

        List<MenuNode> roots = new ArrayList<>();
        for (MenuNode menu : flatMenus) {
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
