package com.meridian.platform.security.config;

import com.meridian.platform.core.result.Result;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.access.AccessDeniedException;

import static org.assertj.core.api.Assertions.assertThat;

class SecurityAuthorizationExceptionHandlerTest {
    private final SecurityAuthorizationExceptionHandler handler =
            new SecurityAuthorizationExceptionHandler();

    @Test
    void accessDeniedUsesUnifiedForbiddenContractAndTraceId() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute("traceId", "trace-42");

        ResponseEntity<Result<Void>> response = handler.handleAccessDenied(
                new AccessDeniedException("Access Denied"), request
        );
        Result<Void> result = response.getBody();

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(result).isNotNull();
        assertThat(result.getCode()).isEqualTo("AUTH_1003");
        assertThat(result.getMessage()).isEqualTo("Permission denied");
        assertThat(result.getTraceId()).isEqualTo("trace-42");
    }
}
