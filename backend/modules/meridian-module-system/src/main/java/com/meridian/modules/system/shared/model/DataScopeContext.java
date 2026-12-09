package com.meridian.modules.system.shared.model;

public record DataScopeContext(
        Long userId,
        Long orgId,
        String orgPath,
        DataScope scope
) {
}
