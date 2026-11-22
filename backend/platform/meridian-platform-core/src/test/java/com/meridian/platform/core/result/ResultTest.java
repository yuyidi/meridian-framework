package com.meridian.platform.core.result;

import com.meridian.platform.core.error.StandardErrorCode;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ResultTest {
    @Test
    void successUsesNumericZeroCodeAndData() {
        Result<String> result = Result.success("healthy");
        assertThat(result.getCode()).isEqualTo(0);
        assertThat(result.getMessage()).isEqualTo("success");
        assertThat(result.getData()).isEqualTo("healthy");
        assertThat(result.getTraceId()).isNull();
    }

    @Test
    void failureKeepsStringErrorCode() {
        Result<Void> result = Result.failure(
            StandardErrorCode.COMMON_SYSTEM_ERROR,
            "System error",
            "trace-1"
        );
        assertThat(result.getCode()).isEqualTo("COMMON_0001");
        assertThat(result.getMessage()).isEqualTo("System error");
        assertThat(result.getData()).isNull();
        assertThat(result.getTraceId()).isEqualTo("trace-1");
    }
}
