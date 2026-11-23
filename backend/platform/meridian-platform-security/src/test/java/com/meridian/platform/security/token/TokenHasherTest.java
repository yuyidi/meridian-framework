package com.meridian.platform.security.token;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TokenHasherTest {

    @Test
    void hashesAreStableAndDoNotExposeValue() {
        TokenHasher hasher = new TokenHasher();

        assertThat(hasher.sha256Hex("abc")).isEqualTo(hasher.sha256Hex("abc"));
        assertThat(hasher.sha256Hex("abc")).hasSize(64);
        assertThat(hasher.sha256Hex("abc")).doesNotContain("abc");
    }
}
