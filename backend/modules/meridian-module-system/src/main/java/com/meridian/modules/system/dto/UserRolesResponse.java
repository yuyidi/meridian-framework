package com.meridian.modules.system.dto;

import java.util.List;

public record UserRolesResponse(
        String userId,
        List<String> roleIds
) {
}
