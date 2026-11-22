package com.meridian.platform.core.exception;

import com.meridian.platform.core.error.ErrorCode;

public class BusinessException extends RuntimeException {
    public static final int DEFAULT_STATUS = 400;

    private final ErrorCode errorCode;
    private final int status;

    public BusinessException(ErrorCode errorCode, String message) {
        this(errorCode, message, DEFAULT_STATUS);
    }

    public BusinessException(ErrorCode errorCode, String message, int status) {
        super(message);
        this.errorCode = errorCode;
        this.status = status;
    }

    public ErrorCode getErrorCode() {
        return errorCode;
    }

    public int getStatus() {
        return status;
    }
}
