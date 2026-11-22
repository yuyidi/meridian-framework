package com.meridian.platform.core.error;

public enum StandardErrorCode implements ErrorCode {
    COMMON_SYSTEM_ERROR("COMMON_0001"),
    COMMON_VALIDATION_ERROR("COMMON_0002"),
    COMMON_NOT_FOUND("COMMON_0404"),
    COMMON_METHOD_NOT_ALLOWED("COMMON_0405"),
    COMMON_UNSUPPORTED_MEDIA_TYPE("COMMON_0415"),
    AUTH_UNAUTHORIZED("AUTH_1002"),
    AUTH_FORBIDDEN("AUTH_1003");

    private final String code;

    StandardErrorCode(String code) {
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
