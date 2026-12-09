package com.meridian.modules.system.user.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.Set;

public record UserCreateRequest(
        @NotBlank
        @Pattern(regexp = "^[a-zA-Z0-9_.-]{3,64}$")
        String username,
        @NotBlank String nickname,
        @NotBlank
        @Size(min = 8, max = 72)
        String password,
        @Email String email,
        @Pattern(regexp = "^$|\\+?[0-9]{5,20}$")
        String phone,
        @NotNull String orgId,
        @NotEmpty Set<String> roleIds,
        @NotNull Integer status,
        String remark
) {}
