package com.meridian.modules.system.user.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.util.Set;

public record UserUpdateRequest(
        @NotBlank String nickname,
        @Email String email,
        @Pattern(regexp = "^$|\\+?[0-9]{5,20}$")
        String phone,
        @NotNull String orgId,
        @NotEmpty Set<String> roleIds,
        String remark
) {}
