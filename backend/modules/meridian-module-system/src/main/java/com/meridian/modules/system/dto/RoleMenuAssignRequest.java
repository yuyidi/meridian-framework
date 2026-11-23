package com.meridian.modules.system.dto;

import jakarta.validation.constraints.NotEmpty;
import java.util.Set;

public record RoleMenuAssignRequest(
        @NotEmpty Set<String> menuIds
) {
}
