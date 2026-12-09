package com.meridian.modules.system.loginlog.mapper;

import com.meridian.modules.system.loginlog.entity.SysLoginLogEntity;
import com.meridian.modules.system.shared.model.DataScopeContext;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

public interface SysLoginLogMapper {
    @Select("""
            <script>
            SELECT l.* FROM sys_login_log l
            LEFT JOIN sys_user u ON u.id = l.user_id
            LEFT JOIN sys_org o ON o.id = u.org_id
            <where>
              <if test="keyword != null and keyword != ''">
                AND (l.username LIKE CONCAT('%', #{keyword}, '%')
                  OR l.ip LIKE CONCAT('%', #{keyword}, '%'))
              </if>
              <if test="loginResult != null">
                AND l.login_result = #{loginResult}
              </if>
              <if test="startTime != null">
                AND l.login_at &gt;= #{startTime}
              </if>
              <if test="endTime != null">
                AND l.login_at &lt;= #{endTime}
              </if>
              <if test="scope.scope.name() != 'ALL'">
                AND l.user_id IS NOT NULL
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
                AND l.user_id = #{scope.userId}
              </if>
            </where>
            ORDER BY l.login_at DESC, l.id DESC
            LIMIT #{size} OFFSET #{offset}
            </script>
            """)
    List<SysLoginLogEntity> selectLoginLogs(
            @Param("keyword") String keyword,
            @Param("loginResult") String loginResult,
            @Param("startTime") LocalDateTime startTime,
            @Param("endTime") LocalDateTime endTime,
            @Param("scope") DataScopeContext scope,
            @Param("size") long size,
            @Param("offset") long offset
    );

    @Select("""
            <script>
            SELECT COUNT(*) FROM sys_login_log l
            LEFT JOIN sys_user u ON u.id = l.user_id
            LEFT JOIN sys_org o ON o.id = u.org_id
            <where>
              <if test="keyword != null and keyword != ''">
                AND (l.username LIKE CONCAT('%', #{keyword}, '%')
                  OR l.ip LIKE CONCAT('%', #{keyword}, '%'))
              </if>
              <if test="loginResult != null">
                AND l.login_result = #{loginResult}
              </if>
              <if test="startTime != null">
                AND l.login_at &gt;= #{startTime}
              </if>
              <if test="endTime != null">
                AND l.login_at &lt;= #{endTime}
              </if>
              <if test="scope.scope.name() != 'ALL'">
                AND l.user_id IS NOT NULL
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
                AND l.user_id = #{scope.userId}
              </if>
            </where>
            </script>
            """)
    long countLoginLogs(
            @Param("keyword") String keyword,
            @Param("loginResult") String loginResult,
            @Param("startTime") LocalDateTime startTime,
            @Param("endTime") LocalDateTime endTime,
            @Param("scope") DataScopeContext scope
    );
}
