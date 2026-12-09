package com.meridian.modules.system.role.dto;

import com.meridian.modules.system.shared.model.DataScope;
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
