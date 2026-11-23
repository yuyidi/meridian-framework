package com.meridian.modules.auth.service;

import com.meridian.modules.auth.entity.RefreshTokenEntity;
import com.meridian.modules.auth.mapper.RefreshTokenMapper;
import com.meridian.platform.core.exception.BusinessException;
import com.meridian.platform.security.config.JwtProperties;
import com.meridian.platform.security.token.OpaqueTokenGenerator;
import com.meridian.platform.security.token.TokenHasher;
import com.meridian.platform.security.user.AuthUser;
import com.meridian.platform.security.user.AuthUserLoader;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class RefreshTokenServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-23T12:00:00Z");
    private static final LocalDateTime NOW_LOCAL = LocalDateTime.parse("2026-11-23T12:00:00");

    private final RefreshTokenMapper mapper = Mockito.mock(RefreshTokenMapper.class);
    private final AuthUserLoader userLoader = Mockito.mock(AuthUserLoader.class);
    private final TokenHasher hasher = new TokenHasher();
    private final OpaqueTokenGenerator tokenGenerator = new OpaqueTokenGenerator();
    private final JwtProperties jwtProperties = new JwtProperties(
            "test-secret-that-is-at-least-32-bytes-long",
            "meridian-test",
            Duration.ofHours(2),
            Duration.ofDays(7)
    );

    private RefreshTokenService service;

    @BeforeEach
    void setUp() {
        service = new RefreshTokenService(
                mapper,
                userLoader,
                hasher,
                tokenGenerator,
                jwtProperties,
                Clock.fixed(NOW, ZoneOffset.UTC)
        );
    }

    @Test
    void issueStoresOnlyOpaqueTokenSha256Hash() {
        Mockito.doAnswer(invocation -> {
            RefreshTokenEntity entity = invocation.getArgument(0);
            entity.setId(10L);
            return 1;
        }).when(mapper).insert(any(RefreshTokenEntity.class));

        RefreshTokenService.IssuedRefreshToken issued = service.issue(1L, "192.0.2.10", "agent");

        ArgumentCaptor<RefreshTokenEntity> captor = ArgumentCaptor.forClass(RefreshTokenEntity.class);
        verify(mapper).insert(captor.capture());
        RefreshTokenEntity stored = captor.getValue();
        assertThat(stored.getId()).isEqualTo(10L);
        assertThat(stored.getUserId()).isEqualTo(1L);
        assertThat(stored.getTokenHash()).isEqualTo(hasher.sha256Hex(issued.value()));
        assertThat(stored.getTokenHash()).doesNotContain(issued.value());
        assertThat(stored.getExpiresAt()).isEqualTo(NOW_LOCAL.plusDays(7));
        assertThat(stored.getCreatedAt()).isEqualTo(NOW_LOCAL);
        assertThat(stored.getRevokedAt()).isNull();
        assertThat(stored.getReplacedBy()).isNull();
        assertThat(stored.getIp()).isEqualTo("192.0.2.10");
        assertThat(stored.getUserAgent()).isEqualTo("agent");
    }

    @Test
    void rotateGeneratesNewTokenAndLinksOldIdToNewId() {
        String oldToken = "old-opaque-token";
        RefreshTokenEntity oldTokenEntity = refreshToken(2L, 1L, hasher.sha256Hex(oldToken));
        oldTokenEntity.setRevokedAt(null);
        when(mapper.findByHash(hasher.sha256Hex(oldToken))).thenReturn(oldTokenEntity);
        when(userLoader.findActiveById(1L)).thenReturn(Optional.of(activeUser()));
        Mockito.doAnswer(invocation -> {
            RefreshTokenEntity entity = invocation.getArgument(0);
            entity.setId(20L);
            return 1;
        }).when(mapper).insert(any(RefreshTokenEntity.class));
        when(mapper.rotate(Mockito.eq(2L), any(LocalDateTime.class), Mockito.eq(20L))).thenReturn(1);

        RefreshTokenService.RotatedRefreshToken rotated = service.rotate(oldToken, "192.0.2.10", "agent");

        assertThat(rotated.oldId()).isEqualTo(2L);
        assertThat(rotated.newId()).isEqualTo(20L);
        assertThat(rotated.userId()).isEqualTo(1L);
        assertThat(rotated.value()).isNotEqualTo(oldToken);
        assertThat(rotated.user()).isEqualTo(activeUser());
        verify(mapper).rotate(2L, NOW_LOCAL, 20L);
    }

    @Test
    void missingRefreshTokenThrowsAuth1004() {
        when(mapper.findByHash(hasher.sha256Hex("unknown"))).thenReturn(null);

        assertThatThrownBy(() -> service.rotate("unknown", "192.0.2.10", "agent"))
                .isInstanceOfSatisfying(BusinessException.class, error -> assertThat(
                        error.getErrorCode().getCode()).isEqualTo("AUTH_1004"));
        verifyNoInteractions(userLoader);
    }

    @Test
    void expiredRefreshTokenThrowsAuth1004() {
        RefreshTokenEntity expired = refreshToken(2L, 1L, hasher.sha256Hex("expired"));
        expired.setExpiresAt(NOW_LOCAL.minusSeconds(1));
        when(mapper.findByHash(hasher.sha256Hex("expired"))).thenReturn(expired);

        assertThatThrownBy(() -> service.rotate("expired", "192.0.2.10", "agent"))
                .isInstanceOfSatisfying(BusinessException.class, error -> assertThat(
                        error.getErrorCode().getCode()).isEqualTo("AUTH_1004"));
    }

    @Test
    void revokedRefreshTokenThrowsAuth1004() {
        RefreshTokenEntity revoked = refreshToken(2L, 1L, hasher.sha256Hex("revoked"));
        revoked.setRevokedAt(NOW_LOCAL.minusMinutes(2));
        when(mapper.findByHash(hasher.sha256Hex("revoked"))).thenReturn(revoked);

        assertThatThrownBy(() -> service.rotate("revoked", "192.0.2.10", "agent"))
                .isInstanceOfSatisfying(BusinessException.class, error -> assertThat(
                        error.getErrorCode().getCode()).isEqualTo("AUTH_1004"));
    }

    @Test
    void refreshRejectsMissingOrDisabledUsersWithAuth1005() {
        RefreshTokenEntity token = refreshToken(2L, 1L, hasher.sha256Hex("disabled-user"));
        when(mapper.findByHash(hasher.sha256Hex("disabled-user"))).thenReturn(token);
        when(userLoader.findActiveById(1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.rotate("disabled-user", "192.0.2.10", "agent"))
                .isInstanceOfSatisfying(BusinessException.class, error -> assertThat(
                        error.getErrorCode().getCode()).isEqualTo("AUTH_1005"));
        verify(mapper, Mockito.never()).rotate(any(), any(), any());
    }

    @Test
    void logoutRevokesMatchingHashWithoutTreatingAbsenceAsFailure() {
        RefreshTokenEntity token = refreshToken(2L, 1L, hasher.sha256Hex("logout-token"));
        when(mapper.findByHash(hasher.sha256Hex("logout-token"))).thenReturn(token);
        when(mapper.revoke(2L, NOW_LOCAL)).thenReturn(1);

        service.revoke("logout-token");

        verify(mapper).revoke(2L, NOW_LOCAL);
    }

    private RefreshTokenEntity refreshToken(long id, long userId, String hash) {
        RefreshTokenEntity entity = new RefreshTokenEntity();
        entity.setId(id);
        entity.setUserId(userId);
        entity.setTokenHash(hash);
        entity.setExpiresAt(NOW_LOCAL.plusDays(6));
        entity.setCreatedAt(NOW_LOCAL.minusDays(1));
        entity.setRevokedAt(null);
        entity.setReplacedBy(null);
        entity.setIp("10.0.0.1");
        entity.setUserAgent("old-agent");
        return entity;
    }

    private AuthUser activeUser() {
        return new AuthUser(1L, "admin", "{noop}encoded", "Administrator", true);
    }
}
