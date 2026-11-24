package com.meridian.modules.system.mapper;

import com.meridian.modules.system.entity.SysLoginLogEntity;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

public interface SysLoginLogMapper {
    @Select("""
            <script>
            SELECT * FROM sys_login_log
            <where>
              <if test="keyword != null and keyword != ''">
                AND (username LIKE CONCAT('%', #{keyword}, '%')
                  OR ip LIKE CONCAT('%', #{keyword}, '%'))
              </if>
              <if test="loginResult != null">
                AND login_result = #{loginResult}
              </if>
              <if test="startTime != null">
                AND login_at &gt;= #{startTime}
              </if>
              <if test="endTime != null">
                AND login_at &lt;= #{endTime}
              </if>
            </where>
            ORDER BY login_at DESC, id DESC
            LIMIT #{size} OFFSET #{offset}
            </script>
            """)
    List<SysLoginLogEntity> selectLoginLogs(
            @Param("keyword") String keyword,
            @Param("loginResult") String loginResult,
            @Param("startTime") LocalDateTime startTime,
            @Param("endTime") LocalDateTime endTime,
            @Param("size") long size,
            @Param("offset") long offset
    );

    @Select("""
            <script>
            SELECT COUNT(*) FROM sys_login_log
            <where>
              <if test="keyword != null and keyword != ''">
                AND (username LIKE CONCAT('%', #{keyword}, '%')
                  OR ip LIKE CONCAT('%', #{keyword}, '%'))
              </if>
              <if test="loginResult != null">
                AND login_result = #{loginResult}
              </if>
              <if test="startTime != null">
                AND login_at &gt;= #{startTime}
              </if>
              <if test="endTime != null">
                AND login_at &lt;= #{endTime}
              </if>
            </where>
            </script>
            """)
    long countLoginLogs(
            @Param("keyword") String keyword,
            @Param("loginResult") String loginResult,
            @Param("startTime") LocalDateTime startTime,
            @Param("endTime") LocalDateTime endTime
    );
}
