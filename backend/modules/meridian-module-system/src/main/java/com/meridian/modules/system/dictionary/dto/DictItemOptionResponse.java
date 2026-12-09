package com.meridian.modules.system.dictionary.dto;

public record DictItemOptionResponse(
        String id,
        String label,
        String value,
        Integer sort
) {
}
