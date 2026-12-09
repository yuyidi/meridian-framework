package com.meridian.modules.system.user.dto;

import java.time.LocalDateTime;

public record UserPageResponse(
        String id,
        String username,
        String nickname,
        String email,
        String phone,
        String orgId,
        Integer status,
        LocalDateTime createdAt
) {
}
