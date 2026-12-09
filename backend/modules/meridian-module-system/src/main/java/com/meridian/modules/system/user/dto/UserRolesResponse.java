package com.meridian.modules.system.user.dto;

import java.util.List;

public record UserRolesResponse(
        String userId,
        List<String> roleIds
) {
}
