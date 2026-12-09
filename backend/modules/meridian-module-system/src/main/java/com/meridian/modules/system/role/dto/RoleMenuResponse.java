package com.meridian.modules.system.role.dto;

import java.util.List;

public record RoleMenuResponse(
        String roleId,
        List<String> menuIds
) {
}
