package com.meridian.modules.system.profile.mapper;

import java.time.LocalDateTime;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

public interface ProfileRefreshTokenMapper {
    @Update("""
            UPDATE sys_refresh_token
            SET revoked_at = #{revokedAt}
            WHERE user_id = #{userId} AND revoked_at IS NULL
            """)
    int revokeAllByUserId(@Param("userId") Long userId, @Param("revokedAt") LocalDateTime revokedAt);
}
