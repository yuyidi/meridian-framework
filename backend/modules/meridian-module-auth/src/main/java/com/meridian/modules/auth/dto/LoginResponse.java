package com.meridian.modules.auth.dto;

import com.meridian.modules.system.shared.model.UserSummary;

public record LoginResponse(
        String accessToken,
        long expiresIn,
        UserSummary user
) {}
