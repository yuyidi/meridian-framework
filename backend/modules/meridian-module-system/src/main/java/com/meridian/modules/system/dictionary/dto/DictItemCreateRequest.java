package com.meridian.modules.system.dictionary.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record DictItemCreateRequest(
        @NotBlank
        @Size(max = 64)
        String label,
        @NotBlank
        @Pattern(regexp = "^[A-Za-z0-9_-]{1,64}$")
        String value,
        @NotNull
        Integer sort,
        @NotNull
        @Min(0)
        @Max(1)
        Integer status,
        @Size(max = 255)
        String remark
) {
}
