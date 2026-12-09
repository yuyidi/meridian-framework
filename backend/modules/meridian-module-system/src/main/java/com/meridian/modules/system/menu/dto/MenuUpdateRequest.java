package com.meridian.modules.system.menu.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record MenuUpdateRequest(
        @NotBlank String name,
        @NotNull Integer type,
        String parentId,
        String routePath,
        String componentKey,
        String permission,
        String icon,
        @NotNull Integer sort,
        @NotNull Boolean visible,
        @NotNull Integer status,
        String remark
) {
}
