package com.meridian.modules.system.organization.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record OrgCreateRequest(
        @NotBlank String name,
        String parentId,
        @NotNull Integer sort,
        @NotNull Integer status,
        String remark
) {
}
