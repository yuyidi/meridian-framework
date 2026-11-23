package com.meridian.modules.system.dto;

public record RoleSummaryResponse(
        String id,
        String name,
        String code,
        Integer status
) {
}
