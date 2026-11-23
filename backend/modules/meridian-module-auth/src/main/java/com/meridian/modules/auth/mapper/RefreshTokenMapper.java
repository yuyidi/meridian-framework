package com.meridian.modules.auth.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.meridian.modules.auth.entity.RefreshTokenEntity;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;

public interface RefreshTokenMapper extends BaseMapper<RefreshTokenEntity> {
    @Select("SELECT * FROM sys_refresh_token WHERE token_hash = #{tokenHash} LIMIT 1")
    RefreshTokenEntity findByHash(String tokenHash);

    @Update("""
            UPDATE sys_refresh_token
            SET revoked_at = #{revokedAt}, replaced_by = #{replacedBy}
            WHERE id = #{id} AND revoked_at IS NULL
            """)
    int rotate(
            @Param("id") Long id,
            @Param("revokedAt") LocalDateTime revokedAt,
            @Param("replacedBy") Long replacedBy
    );

    @Update("UPDATE sys_refresh_token SET revoked_at = #{revokedAt} WHERE id = #{id} AND revoked_at IS NULL")
    int revoke(@Param("id") Long id, @Param("revokedAt") LocalDateTime revokedAt);
}
