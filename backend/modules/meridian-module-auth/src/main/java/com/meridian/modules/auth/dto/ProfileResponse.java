package com.meridian.modules.auth.dto;

import java.util.Set;

public record ProfileResponse(
        String id,
        String username,
        String nickname,
        Set<String> roles
) {}
