package com.meridian.modules.auth.service;

import com.meridian.modules.auth.entity.RefreshTokenEntity;
import com.meridian.modules.auth.error.AuthErrorCode;
import com.meridian.modules.auth.mapper.RefreshTokenMapper;
import com.meridian.platform.core.exception.BusinessException;
import com.meridian.platform.security.config.JwtProperties;
import com.meridian.platform.security.token.OpaqueTokenGenerator;
import com.meridian.platform.security.token.TokenHasher;
import com.meridian.platform.security.user.AuthUser;
import com.meridian.platform.security.user.AuthUserLoader;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Optional;

@Service
public class RefreshTokenService {
    private final RefreshTokenMapper refreshTokenMapper;
    private final AuthUserLoader userLoader;
    private final TokenHasher tokenHasher;
    private final OpaqueTokenGenerator tokenGenerator;
    private final JwtProperties jwtProperties;
    private final Clock clock;

    public RefreshTokenService(
            RefreshTokenMapper refreshTokenMapper,
            AuthUserLoader userLoader,
            TokenHasher tokenHasher,
            OpaqueTokenGenerator tokenGenerator,
            JwtProperties jwtProperties,
            Clock clock
    ) {
        this.refreshTokenMapper = refreshTokenMapper;
        this.userLoader = userLoader;
        this.tokenHasher = tokenHasher;
        this.tokenGenerator = tokenGenerator;
        this.jwtProperties = jwtProperties;
        this.clock = clock;
    }

    public IssuedRefreshToken issue(Long userId, String ip, String userAgent) {
        LocalDateTime now = LocalDateTime.now(clock);
        String token = tokenGenerator.createRefreshToken();
        RefreshTokenEntity entity = new RefreshTokenEntity();
        entity.setUserId(userId);
        entity.setTokenHash(tokenHasher.sha256Hex(token));
        entity.setExpiresAt(now.plus(jwtProperties.refreshTokenTtlSeconds()));
        entity.setCreatedAt(now);
        entity.setIp(ip);
        entity.setUserAgent(userAgent);
        refreshTokenMapper.insert(entity);
        return new IssuedRefreshToken(entity.getId(), token);
    }

    @Transactional
    public RotatedRefreshToken rotate(String token, String ip, String userAgent) {
        LocalDateTime now = LocalDateTime.now(clock);
        RefreshTokenEntity oldToken = Optional.ofNullable(
                refreshTokenMapper.findByHash(tokenHasher.sha256Hex(token))
        ).filter(current -> current.getRevokedAt() == null)
                .filter(current -> current.getExpiresAt().isAfter(now))
                .orElseThrow(() -> invalidRefreshToken());
        AuthUser activeUser = userLoader.findActiveById(oldToken.getUserId())
                .orElseThrow(this::userDisabled);

        String newToken = tokenGenerator.createRefreshToken();
        RefreshTokenEntity newTokenEntity = new RefreshTokenEntity();
        newTokenEntity.setUserId(oldToken.getUserId());
        newTokenEntity.setTokenHash(tokenHasher.sha256Hex(newToken));
        newTokenEntity.setExpiresAt(now.plus(jwtProperties.refreshTokenTtlSeconds()));
        newTokenEntity.setCreatedAt(now);
        newTokenEntity.setIp(ip);
        newTokenEntity.setUserAgent(userAgent);
        refreshTokenMapper.insert(newTokenEntity);

        int rotated = refreshTokenMapper.rotate(oldToken.getId(), now, newTokenEntity.getId());
        if (rotated != 1) {
            throw invalidRefreshToken();
        }
        return new RotatedRefreshToken(
                oldToken.getId(),
                newTokenEntity.getId(),
                oldToken.getUserId(),
                newToken,
                activeUser
        );
    }

    public void revoke(String token) {
        RefreshTokenEntity oldToken = refreshTokenMapper.findByHash(tokenHasher.sha256Hex(token));
        if (oldToken != null) {
            refreshTokenMapper.revoke(oldToken.getId(), LocalDateTime.now(clock));
        }
    }

    private BusinessException invalidRefreshToken() {
        return new BusinessException(AuthErrorCode.REFRESH_TOKEN_INVALID, "Invalid refresh token", 401);
    }

    private BusinessException userDisabled() {
        return new BusinessException(AuthErrorCode.USER_DISABLED, "User is disabled", 403);
    }

    public record IssuedRefreshToken(Long id, String value) {}

    public record RotatedRefreshToken(
            Long oldId,
            Long newId,
            Long userId,
            String value,
            AuthUser user
    ) {}
}
