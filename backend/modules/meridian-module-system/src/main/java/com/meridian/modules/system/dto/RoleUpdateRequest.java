package com.meridian.modules.system.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record RoleUpdateRequest(
        @NotBlank String name,
        String description,
        @NotNull Integer status
) {
}
