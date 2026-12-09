package com.meridian.modules.system.organization.dto;

import java.util.List;

public record OrgTreeResponse(
        String id,
        String parentId,
        String name,
        String path,
        Integer sort,
        Integer status,
        List<OrgTreeResponse> children
) {
}
