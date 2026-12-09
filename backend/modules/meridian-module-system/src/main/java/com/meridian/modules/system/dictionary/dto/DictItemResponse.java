package com.meridian.modules.system.dictionary.dto;

public record DictItemResponse(
        String id,
        String typeId,
        String label,
        String value,
        Integer sort,
        Integer status,
        String remark
) {
}
