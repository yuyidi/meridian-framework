package com.meridian.modules.system.dto;

import java.time.LocalDateTime;

public record OperationLogPageRequest(
        String keyword,
        String module,
        String action,
        String traceId,
        LocalDateTime startTime,
        LocalDateTime endTime,
        Long page,
        Long size
) {
    public long normalizedPage() {
        return page == null || page < 1 ? 1 : page;
    }

    public long normalizedSize() {
        return size == null || size < 1 ? 20 : Math.min(size, 200);
    }
}
