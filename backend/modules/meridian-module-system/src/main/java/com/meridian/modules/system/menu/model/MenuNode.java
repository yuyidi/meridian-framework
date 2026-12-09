package com.meridian.modules.system.menu.model;

import java.util.ArrayList;
import java.util.List;

public record MenuNode(
        String id,
        String parentId,
        String name,
        Integer type,
        String routePath,
        String componentKey,
        String permission,
        String icon,
        Integer sort,
        Boolean visible,
        List<MenuNode> children
) {
    public MenuNode {
        children = children == null ? new ArrayList<>() : new ArrayList<>(children);
    }
}
