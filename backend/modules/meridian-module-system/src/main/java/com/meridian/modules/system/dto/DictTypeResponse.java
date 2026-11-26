package com.meridian.modules.system.dto;

import java.time.LocalDateTime;

public record DictTypeResponse(
        String id,
        String code,
        String name,
        Integer status,
        String remark,
        long itemCount,
        LocalDateTime createdAt
) {
}
