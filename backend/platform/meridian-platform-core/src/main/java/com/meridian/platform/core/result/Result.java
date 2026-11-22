package com.meridian.platform.core.result;

import com.meridian.platform.core.error.ErrorCode;

public final class Result<T> {
    private final String code;
    private final String message;
    private final T data;
    private final String traceId;

    private Result(String code, String message, T data, String traceId) {
        this.code = code;
        this.message = message;
        this.data = data;
        this.traceId = traceId;
    }

    public static Result<Void> success() {
        return success(null);
    }

    public static <T> Result<T> success(T data) {
        return new Result<>("0", "success", data, null);
    }

    public static <T> Result<T> failure(ErrorCode errorCode, String message, String traceId) {
        return new Result<>(errorCode.getCode(), message, null, traceId);
    }

    public String getCode() {
        return code;
    }

    public String getMessage() {
        return message;
    }

    public T getData() {
        return data;
    }

    public String getTraceId() {
        return traceId;
    }
}
