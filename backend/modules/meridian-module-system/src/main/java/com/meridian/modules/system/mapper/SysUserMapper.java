package com.meridian.modules.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.meridian.modules.system.entity.SysUserEntity;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

public interface SysUserMapper extends BaseMapper<SysUserEntity> {
    @Select("""
            SELECT * FROM sys_user
            WHERE username = #{username} AND deleted = 0
            LIMIT 1
            """)
    SysUserEntity selectActiveOrDisabledByUsername(String username);

    @Select("""
            SELECT * FROM sys_user
            WHERE id = #{userId} AND deleted = 0
            LIMIT 1
            """)
    SysUserEntity selectAnyStatusById(Long userId);

    @Select("SELECT COUNT(*) FROM sys_user WHERE deleted = 0")
    long countActiveRecords();

    @Select("""
            <script>
            SELECT COUNT(*) FROM sys_user
            WHERE username = #{username} AND deleted = 0
            <if test="excludingId != null">AND id &lt;&gt; #{excludingId}</if>
            </script>
            """)
    long countDuplicateUsername(@Param("username") String username, @Param("excludingId") Long excludingId);

    @Select("""
            <script>
            SELECT * FROM sys_user
            WHERE deleted = 0
            <if test="status != null">
              AND status = #{status}
            </if>
            <if test="keyword != null and keyword != ''">
              AND (username LIKE CONCAT('%', #{keyword}, '%')
                OR nickname LIKE CONCAT('%', #{keyword}, '%')
                OR email LIKE CONCAT('%', #{keyword}, '%')
                OR phone LIKE CONCAT('%', #{keyword}, '%'))
            </if>
            ORDER BY id DESC
            </script>
            """)
    IPage<SysUserEntity> selectAdministrationUsers(
            Page<SysUserEntity> page,
            @Param("keyword") String keyword,
            @Param("status") Integer status
    );
}
