package com.meridian.modules.system.shared.model;

import java.util.Set;

public record UserSummary(
        String id,
        String username,
        String nickname,
        Set<String> roles
) {}
