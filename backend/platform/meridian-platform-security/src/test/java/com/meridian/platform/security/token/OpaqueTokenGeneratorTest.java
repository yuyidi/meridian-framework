package com.meridian.platform.security.token;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class OpaqueTokenGeneratorTest {

    @Test
    void createsUrlSafeOpaqueTokens() {
        OpaqueTokenGenerator generator = new OpaqueTokenGenerator();
        String token = generator.createRefreshToken();

        assertThat(token).hasSizeGreaterThan(40);
        assertThat(token).matches("[A-Za-z0-9_-]+");
        assertThat(token).isNotEqualTo(generator.createRefreshToken());
    }
}
