package com.meridian.modules.system.dto;

import com.meridian.modules.system.model.DataScope;
import java.time.LocalDateTime;

public record RoleDetailResponse(
        String id,
        String name,
        String code,
        String description,
        Integer status,
        DataScope dataScope,
        LocalDateTime createdAt
) {
}
