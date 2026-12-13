package com.meridian.modules.system.profile.service;

import java.time.LocalDateTime;

import com.meridian.modules.system.profile.mapper.ProfileRefreshTokenMapper;
import org.springframework.stereotype.Service;

@Service
public class ProfileRefreshTokenRevoker {
    private final ProfileRefreshTokenMapper refreshTokenMapper;

    public ProfileRefreshTokenRevoker(ProfileRefreshTokenMapper refreshTokenMapper) {
        this.refreshTokenMapper = refreshTokenMapper;
    }

    public void revokeAllForUser(Long userId) {
        refreshTokenMapper.revokeAllByUserId(userId, LocalDateTime.now());
    }
}
