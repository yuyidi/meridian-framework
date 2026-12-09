package com.meridian.modules.system.shared.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.meridian.modules.system.shared.entity.SysUserEntity;
import com.meridian.modules.system.shared.model.DataScopeContext;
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
            WHERE username = #{username} AND deleted = 0
            LIMIT 1
            FOR UPDATE
            """)
    SysUserEntity selectActiveOrDisabledByUsernameForLogin(String username);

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
            WHERE username = #{username}
            <if test="excludingId != null">AND id &lt;&gt; #{excludingId}</if>
            </script>
            """)
    long countDuplicateUsername(@Param("username") String username, @Param("excludingId") Long excludingId);

    @Select("""
            <script>
            SELECT u.* FROM sys_user u
            LEFT JOIN sys_org o ON o.id = u.org_id AND o.deleted = 0
            WHERE u.deleted = 0
            <if test="status != null">
              AND u.status = #{status}
            </if>
            <if test="keyword != null and keyword != ''">
              AND (u.username LIKE CONCAT('%', #{keyword}, '%')
                OR u.nickname LIKE CONCAT('%', #{keyword}, '%')
                OR u.email LIKE CONCAT('%', #{keyword}, '%')
                OR u.phone LIKE CONCAT('%', #{keyword}, '%'))
            </if>
            <if test="scope.scope.name() == 'ORG_AND_CHILDREN'">
              AND o.path LIKE CONCAT(
                REPLACE(REPLACE(REPLACE(#{scope.orgPath}, '|', '||'), '%', '|%'), '_', '|_'),
                '%'
              ) ESCAPE '|'
            </if>
            <if test="scope.scope.name() == 'ORG_ONLY'">
              AND u.org_id = #{scope.orgId}
            </if>
            <if test="scope.scope.name() == 'SELF'">
              AND u.id = #{scope.userId}
            </if>
            ORDER BY u.id DESC
            </script>
            """)
    IPage<SysUserEntity> selectAdministrationUsers(
            Page<SysUserEntity> page,
            @Param("keyword") String keyword,
            @Param("status") Integer status,
            @Param("scope") DataScopeContext scope
    );
}
