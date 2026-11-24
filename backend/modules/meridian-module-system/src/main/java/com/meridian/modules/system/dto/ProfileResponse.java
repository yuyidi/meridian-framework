package com.meridian.modules.system.dto;

import java.util.List;

public record ProfileResponse(
        String id,
        String username,
        String nickname,
        String email,
        String phone,
        List<String> roles
) {
}
