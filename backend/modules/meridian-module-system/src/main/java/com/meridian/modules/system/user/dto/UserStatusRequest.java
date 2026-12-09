package com.meridian.modules.system.user.dto;

import jakarta.validation.constraints.NotNull;

public record UserStatusRequest(@NotNull Integer status) {}
