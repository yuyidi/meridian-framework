package com.meridian.platform.core.result;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ResultTest {
    @Test
    void successUsesZeroCodeAndData() {
        Result<String> result = Result.success("healthy");
        assertThat(result.getCode()).isEqualTo("0");
        assertThat(result.getMessage()).isEqualTo("success");
        assertThat(result.getData()).isEqualTo("healthy");
        assertThat(result.getTraceId()).isNull();
    }
}
