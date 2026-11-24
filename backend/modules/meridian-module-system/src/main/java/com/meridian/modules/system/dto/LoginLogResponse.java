package com.meridian.modules.system.dto;

public record LoginLogResponse(
        String id,
        String username,
        String userId,
        String loginResult,
        String failureReason,
        String ip,
        String userAgent,
        String loginAt
) {
}
