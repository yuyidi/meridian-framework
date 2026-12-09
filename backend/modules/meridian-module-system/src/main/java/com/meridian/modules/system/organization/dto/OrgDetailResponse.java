package com.meridian.modules.system.organization.dto;

public record OrgDetailResponse(
        String id,
        String parentId,
        String name,
        String path,
        Integer sort,
        Integer status,
        String remark
) {
}
