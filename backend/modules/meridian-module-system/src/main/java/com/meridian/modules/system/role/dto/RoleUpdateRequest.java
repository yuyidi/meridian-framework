package com.meridian.modules.system.role.dto;

import com.meridian.modules.system.shared.model.DataScope;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record RoleUpdateRequest(
        @NotBlank String name,
        String description,
        @NotNull Integer status,
        DataScope dataScope
) {
}
