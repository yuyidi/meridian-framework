package com.meridian.modules.system.dictionary.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record DictTypeUpdateRequest(
        @NotBlank
        @Pattern(regexp = "^[a-z][a-z0-9-]{1,63}$")
        String code,
        @NotBlank
        @Size(max = 64)
        String name,
        @NotNull
        @Min(0)
        @Max(1)
        Integer status,
        @Size(max = 255)
        String remark
) {
}
