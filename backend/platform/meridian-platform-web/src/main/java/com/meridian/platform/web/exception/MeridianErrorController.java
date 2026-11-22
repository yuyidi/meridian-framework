package com.meridian.platform.web.exception;

import com.meridian.platform.core.error.ErrorCode;
import com.meridian.platform.core.error.StandardErrorCode;
import com.meridian.platform.core.result.Result;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.boot.webmvc.error.ErrorController;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class MeridianErrorController implements ErrorController {
    @RequestMapping("/error")
    public ResponseEntity<Result<Void>> error(HttpServletRequest request) {
        int status = status(request);
        return ResponseEntity.status(status)
            .body(Result.failure(errorCode(status), message(status), traceId(request)));
    }

    private int status(HttpServletRequest request) {
        Object status = request.getAttribute("jakarta.servlet.error.status_code");
        return status instanceof Integer integerValue ? integerValue : 500;
    }

    private ErrorCode errorCode(int status) {
        return switch (status) {
            case 400 -> StandardErrorCode.COMMON_VALIDATION_ERROR;
            case 404 -> StandardErrorCode.COMMON_NOT_FOUND;
            case 405 -> StandardErrorCode.COMMON_METHOD_NOT_ALLOWED;
            case 415 -> StandardErrorCode.COMMON_UNSUPPORTED_MEDIA_TYPE;
            default -> StandardErrorCode.COMMON_SYSTEM_ERROR;
        };
    }

    private String message(int status) {
        return switch (status) {
            case 400 -> "Request validation failed";
            case 404 -> "Resource not found";
            case 405 -> "Request method not allowed";
            case 415 -> "Unsupported media type";
            default -> "System error";
        };
    }

    private String traceId(HttpServletRequest request) {
        Object traceId = request.getAttribute("traceId");
        return traceId == null ? null : String.valueOf(traceId);
    }
}
