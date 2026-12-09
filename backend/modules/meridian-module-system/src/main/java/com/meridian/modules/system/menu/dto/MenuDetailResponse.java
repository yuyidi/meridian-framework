package com.meridian.modules.system.menu.dto;

import java.util.List;

public record MenuDetailResponse(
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
        Integer status,
        String remark,
        List<MenuDetailResponse> children
) {
}
