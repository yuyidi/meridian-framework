package com.meridian.modules.system.operationlog.dto;

public record OperationLogRecord(
        String traceId,
        Long userId,
        String username,
        String module,
        String action,
        String method,
        String path,
        String requestParams,
        String responseCode,
        String errorMessage,
        long costMs,
        String ip,
        String userAgent
) {
}
