package com.meridian.modules.system.dto;

import java.util.List;

public record RoleMenuResponse(
        String roleId,
        List<String> menuIds
) {
}
