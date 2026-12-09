package com.meridian.modules.system.profile.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record ProfileUpdateRequest(
        @NotBlank String nickname,
        @Email String email,
        @Pattern(regexp = "^$|\\+?[0-9]{5,20}$") String phone
) {
}
