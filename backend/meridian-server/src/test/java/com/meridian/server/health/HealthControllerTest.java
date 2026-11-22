package com.meridian.server.health;

import com.meridian.platform.core.result.Result;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class HealthControllerTest {
    @Test
    void healthReturnsServiceNameAndStatus() {
        Result<HealthResponse> result = new HealthController().health();
        assertThat(result.getData().service()).isEqualTo("meridian-framework");
        assertThat(result.getData().status()).isEqualTo("UP");
    }
}
