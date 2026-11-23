package com.meridian.platform.security.jwt;

import com.meridian.platform.security.config.JwtProperties;
import java.time.Duration;
import java.time.Instant;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtValidationException;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtTokenServiceTest {

    private static final String SECRET = "test-secret-test-secret-test-secret-123456";
    private static final String ISSUER = "meridian-framework";

    @Test
    void issueAndParseAccessToken() {
        JwtProperties properties = properties();
        JwtTokenService service = new JwtTokenService(properties);

        JwtTokenService.IssuedToken issued = service.issueAccessToken(1L, "admin");
        Jwt parsed = service.parseAccessJwt(issued.value());

        assertThat(parsed.getSubject()).isEqualTo("1");
        assertThat(parsed.getClaimAsString("username")).isEqualTo("admin");
        assertThat(parsed.getClaimAsString("token_use")).isEqualTo("access");
        assertThat(parsed.getClaimAsString("iss")).isEqualTo(ISSUER);
    }

    @Test
    void decoderRejectsWrongIssuer() {
        JwtTokenService service = new JwtTokenService(properties());
        String foreignToken = tokenWithSameSignatureButIssuer("https://foreign.example");

        assertThatThrownBy(() -> service.parseAccessJwt(foreignToken))
                .isInstanceOf(JwtValidationException.class);
    }

    @Test
    void decoderRejectsRefreshUseClaim() {
        JwtTokenService service = new JwtTokenService(properties());
        String refreshToken = tokenWithSameSignatureButTokenUse("refresh");

        assertThatThrownBy(() -> service.parseAccessJwt(refreshToken))
                .isInstanceOf(JwtValidationException.class);
    }

    @Test
    void decoderRejectsExpiredAccessToken() {
        JwtTokenService service = new JwtTokenService(properties());
        Instant issuedAt = Instant.now().minusSeconds(240);
        Instant expiresAt = issuedAt.plusSeconds(120);
        String expiredToken = signedTokenWithTimes(ISSUER, "access", issuedAt, expiresAt, issuedAt);

        assertThatThrownBy(() -> service.parseAccessJwt(expiredToken))
                .isInstanceOf(JwtValidationException.class);
    }

    @Test
    void decoderRejectsNotYetValidAccessToken() {
        JwtTokenService service = new JwtTokenService(properties());
        Instant notBefore = Instant.now().plusSeconds(120);
        Instant expiresAt = notBefore.plusSeconds(120);
        String futureToken = signedTokenWithTimes(ISSUER, "access", notBefore, expiresAt, notBefore);

        assertThatThrownBy(() -> service.parseAccessJwt(futureToken))
                .isInstanceOf(JwtValidationException.class);
    }

    private JwtProperties properties() {
        return new JwtProperties(
                SECRET,
                ISSUER,
                Duration.ofSeconds(120),
                Duration.ofDays(7)
        );
    }

    private String tokenWithSameSignatureButIssuer(String issuer) {
        return signedToken(issuer, "access");
    }

    private String tokenWithSameSignatureButTokenUse(String tokenUse) {
        return signedToken(ISSUER, tokenUse);
    }

    private String signedToken(String issuer, String tokenUse) {
        Instant issuedAt = Instant.now();
        return signedTokenWithTimes(
                issuer,
                tokenUse,
                issuedAt,
                issuedAt.plusSeconds(120),
                issuedAt
        );
    }

    private String signedTokenWithTimes(
            String issuer,
            String tokenUse,
            Instant issuedAt,
            Instant expiresAt,
            Instant notBefore
    ) {
        SecretKeySpec key = new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        NimbusJwtEncoder encoder = NimbusJwtEncoder.withSecretKey(key).build();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(issuer)
                .subject("1")
                .id(UUID.randomUUID().toString())
                .issuedAt(issuedAt)
                .expiresAt(expiresAt)
                .notBefore(notBefore)
                .claim("username", "admin")
                .claim("token_use", tokenUse)
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }
}
