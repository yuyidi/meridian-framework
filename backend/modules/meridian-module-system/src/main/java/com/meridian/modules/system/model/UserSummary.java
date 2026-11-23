package com.meridian.modules.system.model;

import java.util.Set;

public record UserSummary(
        String id,
        String username,
        String nickname,
        Set<String> roles
) {}
