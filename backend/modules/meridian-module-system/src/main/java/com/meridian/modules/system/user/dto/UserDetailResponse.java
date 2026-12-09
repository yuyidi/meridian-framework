package com.meridian.modules.system.user.dto;

import java.time.LocalDateTime;
import java.util.List;

public record UserDetailResponse(
        String id,
        String username,
        String nickname,
        String email,
        String phone,
        String orgId,
        String orgName,
        Integer status,
        List<String> roleIds,
        List<String> roleNames,
        LocalDateTime lastLoginAt,
        LocalDateTime createdAt,
        String remark
) {}
