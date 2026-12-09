package com.meridian.modules.system.role.dto;

import com.meridian.modules.system.shared.model.DataScope;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public record RoleCreateRequest(
        @NotBlank String name,
        @NotBlank @Pattern(regexp = "^[A-Z][A-Z0-9_]{1,63}$") String code,
        String description,
        @NotNull Integer status,
        DataScope dataScope
) {
}
