package com.meridian.modules.system.configuration.dto;

import jakarta.validation.constraints.NotBlank;

public record ConfigUpdateItemRequest(
        @NotBlank String configKey,
        @NotBlank String configValue
) {
}
