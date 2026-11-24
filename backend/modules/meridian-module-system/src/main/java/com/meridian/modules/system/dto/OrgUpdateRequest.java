package com.meridian.modules.system.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record OrgUpdateRequest(
        @NotBlank String name,
        String parentId,
        @NotNull Integer sort,
        @NotNull Integer status,
        String remark
) {
}
