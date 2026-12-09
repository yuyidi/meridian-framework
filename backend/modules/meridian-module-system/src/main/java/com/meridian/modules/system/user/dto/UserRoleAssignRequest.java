package com.meridian.modules.system.user.dto;

import jakarta.validation.constraints.NotEmpty;
import java.util.Set;

public record UserRoleAssignRequest(
        @NotEmpty Set<String> roleIds
) {
}
