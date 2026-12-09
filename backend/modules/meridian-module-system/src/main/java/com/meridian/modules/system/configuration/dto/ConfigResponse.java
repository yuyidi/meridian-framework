package com.meridian.modules.system.configuration.dto;

public record ConfigResponse(
        String id,
        String configKey,
        String configName,
        String configValue,
        String valueType,
        String description
) {
}
