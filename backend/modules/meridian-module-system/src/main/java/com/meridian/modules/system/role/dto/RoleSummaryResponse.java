package com.meridian.modules.system.role.dto;

import com.meridian.modules.system.shared.model.DataScope;

public record RoleSummaryResponse(
        String id,
        String name,
        String code,
        Integer status,
        DataScope dataScope
) {
}
