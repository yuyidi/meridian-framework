package com.meridian.modules.system.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import java.util.List;

public record ConfigUpdateRequest(
        @NotEmpty List<@Valid ConfigUpdateItemRequest> configs
) {
}
