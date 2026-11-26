package com.meridian.modules.system.dto;

public record DictItemOptionResponse(
        String id,
        String label,
        String value,
        Integer sort
) {
}
