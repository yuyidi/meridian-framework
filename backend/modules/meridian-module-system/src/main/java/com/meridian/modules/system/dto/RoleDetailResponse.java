package com.meridian.modules.system.dto;

import java.time.LocalDateTime;

public record RoleDetailResponse(
        String id,
        String name,
        String code,
        String description,
        Integer status,
        LocalDateTime createdAt
) {
}
