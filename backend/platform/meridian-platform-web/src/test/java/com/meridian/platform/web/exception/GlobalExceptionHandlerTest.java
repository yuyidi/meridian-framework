package com.meridian.platform.web.exception;

import com.meridian.platform.core.error.StandardErrorCode;
import com.meridian.platform.core.exception.BusinessException;
import com.meridian.platform.core.result.Result;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;

class GlobalExceptionHandlerTest {
    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void businessExceptionUsesErrorCodeStatusAndRequestTraceId() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute("traceId", "trace-1");

        ResponseEntity<Result<Void>> response = handler.handleBusinessException(
            new BusinessException(StandardErrorCode.AUTH_FORBIDDEN, "No permission", 403), request);
        Result<Void> result = response.getBody();

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(result).isNotNull();
        assertThat(result.getCode()).isEqualTo("AUTH_1003");
        assertThat(result.getMessage()).isEqualTo("No permission");
        assertThat(result.getTraceId()).isEqualTo("trace-1");
    }
}
