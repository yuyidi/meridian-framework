package com.meridian.platform.security.jwt;

import com.meridian.platform.security.config.JwtProperties;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;

import static org.assertj.core.api.Assertions.assertThat;

class JwtTokenServiceTest {

    @Test
    void issueAndParseAccessToken() {
        JwtProperties properties = new JwtProperties(
                "test-secret-test-secret-test-secret-123456",
                "meridian-framework",
                Duration.ofSeconds(120),
                Duration.ofDays(7)
        );
        JwtTokenService service = new JwtTokenService(properties);

        JwtTokenService.IssuedToken issued = service.issueAccessToken(1L, "admin");
        Jwt parsed = service.parseAccessJwt(issued.value());

        assertThat(parsed.getSubject()).isEqualTo("1");
        assertThat(parsed.getClaimAsString("username")).isEqualTo("admin");
        assertThat(parsed.getClaimAsString("token_use")).isEqualTo("access");
        assertThat(parsed.getClaimAsString("iss")).isEqualTo("meridian-framework");
    }
}
