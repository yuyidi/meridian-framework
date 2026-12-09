package com.meridian.modules.system.operationlog.dto;

public record OperationLogResponse(
        String id,
        String traceId,
        String userId,
        String username,
        String module,
        String action,
        String method,
        String path,
        String requestParams,
        String responseCode,
        String errorMessage,
        Long costMs,
        String ip,
        String userAgent,
        String operationAt
) {
}
