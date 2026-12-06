package com.meridian.modules.auth.error;

import com.meridian.platform.core.error.ErrorCode;

public enum AuthErrorCode implements ErrorCode {
    INVALID_CREDENTIALS("AUTH_1001"),
    REFRESH_TOKEN_INVALID("AUTH_1004"),
    USER_DISABLED("AUTH_1005"),
    REFRESH_CONFIRMATION_REQUIRED("AUTH_1006"),
    LOGIN_THROTTLED("AUTH_1007");

    private final String code;

    AuthErrorCode(String code) {
        this.code = code;
    }

    @Override
    public String getCode() {
        return code;
    }
}
