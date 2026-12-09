package com.meridian.modules.system.loginlog.dto;

import java.time.LocalDateTime;
import org.springframework.format.annotation.DateTimeFormat;

public record LoginLogPageRequest(
        String keyword,
        String result,
        @DateTimeFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss") LocalDateTime startTime,
        @DateTimeFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss") LocalDateTime endTime,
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
