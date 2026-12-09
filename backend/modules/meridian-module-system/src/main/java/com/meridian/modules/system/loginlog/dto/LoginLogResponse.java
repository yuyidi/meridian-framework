package com.meridian.modules.system.loginlog.dto;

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
