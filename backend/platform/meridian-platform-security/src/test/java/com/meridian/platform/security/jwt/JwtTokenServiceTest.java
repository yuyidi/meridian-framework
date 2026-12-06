package com.meridian.platform.security.jwt;

import com.meridian.platform.security.config.JwtProperties;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.time.Duration;
import java.time.Instant;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;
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

        JwtTokenService.IssuedToken issued = service.issueAccessToken(
                1L, "admin", List.of("ROLE_SUPER_ADMIN", "PERMISSION_system:user:list"));
        Jwt parsed = service.parseAccessJwt(issued.value());

        assertThat(parsed.getSubject()).isEqualTo("1");
        assertThat(parsed.getClaimAsString("username")).isEqualTo("admin");
        assertThat(parsed.getClaimAsString("token_use")).isEqualTo("access");
        assertThat(parsed.getClaimAsString("iss")).isEqualTo(ISSUER);
        assertThat(parsed.getClaimAsStringList("authorities"))
                .containsExactly("ROLE_SUPER_ADMIN", "PERMISSION_system:user:list");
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

    @Test
    void decoderRejectsAccessTokenWithoutExpiresAt() {
        JwtTokenService service = new JwtTokenService(properties());
        Instant issuedAt = Instant.now();
        String tokenWithoutExpiry = signedToken(
                ISSUER, "access", issuedAt, null, issuedAt, true, false);

        assertThatThrownBy(() -> service.parseAccessJwt(tokenWithoutExpiry))
                .isInstanceOf(JwtValidationException.class);
    }

    @Test
    void decoderRejectsAccessTokenWithoutIssuedAt() {
        JwtTokenService service = new JwtTokenService(properties());
        Instant issuedAt = Instant.now();
        String tokenWithoutIssueTime = signedRawTokenWithoutIssuedAt(issuedAt.plusSeconds(120));

        assertThatThrownBy(() -> service.parseAccessJwt(tokenWithoutIssueTime))
                .isInstanceOf(JwtValidationException.class);
    }

    @Test
    void decoderRejectsAccessTokenWithReversedTimestamps() {
        JwtTokenService service = new JwtTokenService(properties());
        Instant issuedAt = Instant.now().plusSeconds(30);
        Instant expiresAt = issuedAt.minusSeconds(10);
        String reversedToken = signedRawTokenWithTimes(issuedAt, expiresAt);

        assertThatThrownBy(() -> service.parseAccessJwt(reversedToken))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void decoderRejectsAccessTokenWithEqualTimestamps() {
        JwtTokenService service = new JwtTokenService(properties());
        Instant timestamp = Instant.now().plusSeconds(30);
        String zeroLifetimeToken = signedRawTokenWithTimes(timestamp, timestamp);

        assertThatThrownBy(() -> service.parseAccessJwt(zeroLifetimeToken))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void decoderRejectsAccessTokenLongerThanConfiguredLifetimePlusClockSkew() {
        JwtTokenService service = new JwtTokenService(properties());
        Instant issuedAt = Instant.now();
        Instant expiresAt = issuedAt.plusSeconds(181);
        String excessiveLifetimeToken = signedToken(
                ISSUER, "access", issuedAt, expiresAt, issuedAt, true, true);

        assertThatThrownBy(() -> service.parseAccessJwt(excessiveLifetimeToken))
                .isInstanceOf(JwtValidationException.class);
    }

    @Test
    void decoderAcceptsAccessTokenAtConfiguredLifetimePlusClockSkew() {
        JwtTokenService service = new JwtTokenService(properties());
        Instant issuedAt = Instant.now();
        Instant expiresAt = issuedAt.plusSeconds(180);
        String maximumLifetimeToken = signedToken(
                ISSUER, "access", issuedAt, expiresAt, issuedAt, true, true);

        assertThat(service.parseAccessJwt(maximumLifetimeToken).getSubject()).isEqualTo("1");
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

    private String signedRawTokenWithoutIssuedAt(Instant expiresAt) {
        try {
            JWTClaimsSet claims = new JWTClaimsSet.Builder()
                    .issuer(ISSUER)
                    .subject("1")
                    .jwtID(UUID.randomUUID().toString())
                    .expirationTime(java.util.Date.from(expiresAt))
                    .notBeforeTime(java.util.Date.from(Instant.now()))
                    .claim("username", "admin")
                    .claim("token_use", "access")
                    .build();
            SignedJWT signedJwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
            signedJwt.sign(new MACSigner(SECRET.getBytes(StandardCharsets.UTF_8)));
            return signedJwt.serialize();
        } catch (Exception exception) {
            throw new AssertionError("Could not sign JWT without issued-at", exception);
        }
    }

    private String signedRawTokenWithTimes(Instant issuedAt, Instant expiresAt) {
        try {
            JWTClaimsSet claims = new JWTClaimsSet.Builder()
                    .issuer(ISSUER)
                    .subject("1")
                    .jwtID(UUID.randomUUID().toString())
                    .issueTime(java.util.Date.from(issuedAt))
                    .expirationTime(java.util.Date.from(expiresAt))
                    .notBeforeTime(java.util.Date.from(Instant.now()))
                    .claim("username", "admin")
                    .claim("token_use", "access")
                    .build();
            SignedJWT signedJwt = new SignedJWT(
                    new JWSHeader(JWSAlgorithm.HS256),
                    claims
            );
            signedJwt.sign(new MACSigner(SECRET.getBytes(StandardCharsets.UTF_8)));
            return signedJwt.serialize();
        } catch (Exception exception) {
            throw new AssertionError("Could not sign invalid-lifetime JWT", exception);
        }
    }

    private String signedToken(String issuer, String tokenUse) {
        Instant issuedAt = Instant.now();
        return signedToken(
                issuer, tokenUse, issuedAt, issuedAt.plusSeconds(120), issuedAt, true, true);
    }

    private String signedTokenWithTimes(
            String issuer,
            String tokenUse,
            Instant issuedAt,
            Instant expiresAt,
            Instant notBefore
    ) {
        return signedToken(issuer, tokenUse, issuedAt, expiresAt, notBefore, true, true);
    }

    private String signedToken(
            String issuer,
            String tokenUse,
            Instant issuedAt,
            Instant expiresAt,
            Instant notBefore,
            boolean includeIssuedAt,
            boolean includeExpiresAt
    ) {
        SecretKeySpec key = new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        NimbusJwtEncoder encoder = NimbusJwtEncoder.withSecretKey(key).build();
        JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
                .issuer(issuer)
                .subject("1")
                .id(UUID.randomUUID().toString());
        if (includeIssuedAt) {
            claims.issuedAt(issuedAt);
        }
        if (includeExpiresAt) {
            claims.expiresAt(expiresAt);
        }
        claims.notBefore(notBefore)
                .claim("username", "admin")
                .claim("token_use", tokenUse)
                .claim("authorities", List.of("ROLE_USER"));
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims.build())).getTokenValue();
    }
}
