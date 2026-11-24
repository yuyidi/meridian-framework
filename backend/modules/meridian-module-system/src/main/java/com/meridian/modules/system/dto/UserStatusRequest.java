package com.meridian.modules.system.dto;

import jakarta.validation.constraints.NotNull;

public record UserStatusRequest(@NotNull Integer status) {}
