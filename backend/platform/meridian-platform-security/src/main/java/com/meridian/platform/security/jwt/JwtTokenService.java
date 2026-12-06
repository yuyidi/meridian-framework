package com.meridian.platform.security.jwt;

import com.meridian.platform.security.config.JwtProperties;
import java.time.Duration;
import java.time.Instant;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.MappedJwtClaimSetConverter;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.stereotype.Service;

@Service
public class JwtTokenService {
    private static final long CLOCK_SKEW_SECONDS = 60;

    private final JwtProperties properties;
    private final NimbusJwtEncoder encoder;
    private final NimbusJwtDecoder decoder;

    public JwtTokenService(JwtProperties properties) {
        this.properties = properties;
        SecretKeySpec key = new SecretKeySpec(
                properties.secret().getBytes(StandardCharsets.UTF_8),
                "HmacSHA256"
        );
        this.encoder = NimbusJwtEncoder.withSecretKey(key).build();
        this.decoder = NimbusJwtDecoder.withSecretKey(key)
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
        this.decoder.setClaimSetConverter(meridianClaimSetConverter());
        this.decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefault(),
                accessTokenValidator()
        ));
    }

    public IssuedToken issueAccessToken(Long userId, String username, Collection<String> authorities) {
        Instant issuedAt = Instant.now();
        Instant expiresAt = issuedAt.plus(properties.accessTokenTtlSeconds());
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(properties.issuer())
                .subject(String.valueOf(userId))
                .id(UUID.randomUUID().toString())
                .issuedAt(issuedAt)
                .expiresAt(expiresAt)
                .claim("username", username)
                .claim("token_use", "access")
                .claim("authorities", List.copyOf(authorities))
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        String token = encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        return new IssuedToken(token, expiresAt);
    }

    public Jwt parseAccessJwt(String token) {
        return decoder.decode(token);
    }

    public JwtDecoder jwtDecoder() {
        return decoder;
    }

    private Converter<Map<String, Object>, Map<String, Object>> meridianClaimSetConverter() {
        MappedJwtClaimSetConverter defaultConverter = MappedJwtClaimSetConverter.withDefaults(Map.of());
        return claims -> {
            Map<String, Object> convertedClaims = defaultConverter.convert(claims);
            if (!claims.containsKey("iat")) {
                convertedClaims.remove("iat");
            }
            return convertedClaims;
        };
    }

    private OAuth2TokenValidator<Jwt> accessTokenValidator() {
        return jwt -> {
            Collection<OAuth2Error> errors = new ArrayList<>();
            Instant issuedAt = jwt.getIssuedAt();
            Instant expiresAt = jwt.getExpiresAt();
            if (issuedAt == null || expiresAt == null) {
                errors.add(new OAuth2Error(
                        "invalid_token",
                        "Access token issued-at and expiry claims are required",
                        "https://tools.ietf.org/html/rfc6750#section-3.1"
                ));
            } else if (!expiresAt.isAfter(issuedAt)) {
                errors.add(new OAuth2Error(
                        "invalid_token",
                        "Access token expiry must be after its issued-at time",
                        "https://tools.ietf.org/html/rfc6750#section-3.1"
                ));
            } else if (Duration.between(issuedAt, expiresAt)
                    .compareTo(properties.accessTokenTtlSeconds().plusSeconds(CLOCK_SKEW_SECONDS)) > 0) {
                errors.add(new OAuth2Error(
                        "invalid_token",
                        "Access token lifetime exceeds the configured maximum",
                        "https://tools.ietf.org/html/rfc6750#section-3.1"
                ));
            }
            if (!properties.issuer().equals(jwt.getClaimAsString("iss"))) {
                errors.add(new OAuth2Error(
                        "invalid_token",
                        "Issuer does not match",
                        "https://tools.ietf.org/html/rfc6750#section-3.1"
                ));
            }
            if (!"access".equals(jwt.getClaimAsString("token_use"))) {
                errors.add(new OAuth2Error(
                        "invalid_token",
                        "Token is not an access token",
                        "https://tools.ietf.org/html/rfc6750#section-3.1"
                ));
            }
            if (!hasValidAuthorities(jwt)) {
                errors.add(new OAuth2Error(
                        "invalid_token",
                        "Access token authorities claim is required and must contain strings",
                        "https://tools.ietf.org/html/rfc6750#section-3.1"
                ));
            }
            return errors.isEmpty()
                    ? OAuth2TokenValidatorResult.success()
                    : OAuth2TokenValidatorResult.failure(errors);
        };
    }

    private boolean hasValidAuthorities(Jwt jwt) {
        Object claim = jwt.getClaim("authorities");
        if (!(claim instanceof Collection<?> authorities)) {
            return false;
        }
        for (Object authority : authorities) {
            if (!(authority instanceof String value) || value.isBlank()) {
                return false;
            }
        }
        return true;
    }

    public long accessTtlSeconds() {
        return properties.accessTokenTtlSeconds().toSeconds();
    }

    public record IssuedToken(String value, Instant expiresAt) {}
}
