package com.meridian.modules.system.dictionary.dto;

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
