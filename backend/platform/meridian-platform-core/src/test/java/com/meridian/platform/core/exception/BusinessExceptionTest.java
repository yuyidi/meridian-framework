package com.meridian.platform.core.exception;

import com.meridian.platform.core.error.StandardErrorCode;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class BusinessExceptionTest {
    @Test
    void businessExceptionDefaultsToBadRequest() {
        BusinessException exception = new BusinessException(
            StandardErrorCode.COMMON_SYSTEM_ERROR,
            "Invalid state"
        );

        assertThat(exception.getStatus()).isEqualTo(400);
    }

    @Test
    void businessExceptionCarriesExplicitHttpStatus() {
        BusinessException exception = new BusinessException(
            StandardErrorCode.AUTH_FORBIDDEN,
            "No permission",
            403
        );

        assertThat(exception.getStatus()).isEqualTo(403);
        assertThat(exception.getErrorCode()).isEqualTo(StandardErrorCode.AUTH_FORBIDDEN);
    }
}
