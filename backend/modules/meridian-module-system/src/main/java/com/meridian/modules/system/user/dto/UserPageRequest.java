package com.meridian.modules.system.user.dto;

public record UserPageRequest(
        String keyword,
        Integer status,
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
