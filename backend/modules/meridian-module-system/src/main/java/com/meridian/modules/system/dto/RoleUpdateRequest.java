package com.meridian.modules.system.dto;

import com.meridian.modules.system.model.DataScope;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record RoleUpdateRequest(
        @NotBlank String name,
        String description,
        @NotNull Integer status,
        DataScope dataScope
) {
}
