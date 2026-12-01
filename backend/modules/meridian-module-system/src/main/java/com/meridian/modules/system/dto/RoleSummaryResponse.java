package com.meridian.modules.system.dto;

import com.meridian.modules.system.model.DataScope;

public record RoleSummaryResponse(
        String id,
        String name,
        String code,
        Integer status,
        DataScope dataScope
) {
}
