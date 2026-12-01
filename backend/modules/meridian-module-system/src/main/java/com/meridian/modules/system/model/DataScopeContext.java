package com.meridian.modules.system.model;

public record DataScopeContext(
        Long userId,
        Long orgId,
        String orgPath,
        DataScope scope
) {
}
