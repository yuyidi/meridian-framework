package com.meridian.modules.system.profile.service;

import java.time.LocalDateTime;

import com.meridian.modules.system.profile.mapper.ProfileRefreshTokenMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProfileRefreshTokenRevokerTest {
    private static final Long USER_ID = 61L;

    @Mock
    private ProfileRefreshTokenMapper refreshTokenMapper;

    @InjectMocks
    private ProfileRefreshTokenRevoker revoker;

    @Test
    void revokesEveryActiveRefreshTokenForTheUser() {
        when(refreshTokenMapper.revokeAllByUserId(eq(USER_ID), any(LocalDateTime.class))).thenReturn(3);
        LocalDateTime earliestAllowedTimestamp = LocalDateTime.now().minusSeconds(1);

        revoker.revokeAllForUser(USER_ID);

        ArgumentCaptor<LocalDateTime> timestampCaptor =
                ArgumentCaptor.forClass(LocalDateTime.class);
        verify(refreshTokenMapper).revokeAllByUserId(eq(USER_ID), timestampCaptor.capture());
        assertThat(timestampCaptor.getValue())
                .isAfter(earliestAllowedTimestamp)
                .isBefore(LocalDateTime.now().plusSeconds(1));
    }

    @Test
    void revocationCountDoesNotChangeTheOutcome() {
        when(refreshTokenMapper.revokeAllByUserId(eq(USER_ID), any(LocalDateTime.class))).thenReturn(0);

        revoker.revokeAllForUser(USER_ID);

        verify(refreshTokenMapper).revokeAllByUserId(eq(USER_ID), any(LocalDateTime.class));
    }

    @Test
    void mapperFailuresPropagateToTheCaller() {
        IllegalStateException failure = new IllegalStateException("database unavailable");
        when(refreshTokenMapper.revokeAllByUserId(eq(USER_ID), any(LocalDateTime.class))).thenThrow(failure);

        assertThatThrownBy(() -> revoker.revokeAllForUser(USER_ID)).isSameAs(failure);

        verify(refreshTokenMapper).revokeAllByUserId(eq(USER_ID), any(LocalDateTime.class));
    }
}
