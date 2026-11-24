package com.meridian.modules.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.meridian.modules.system.entity.SysOperationLogEntity;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

public interface SysOperationLogMapper extends BaseMapper<SysOperationLogEntity> {
    @Select("""
            <script>
            SELECT id, trace_id, user_id, username, module, action, method, path,
                   request_params, response_code, error_message, cost_ms, ip, user_agent, operation_at
            FROM sys_operation_log
            <where>
              <if test="keyword != null and keyword != ''">
                AND (username LIKE CONCAT('%', #{keyword}, '%')
                  OR module LIKE CONCAT('%', #{keyword}, '%')
                  OR action LIKE CONCAT('%', #{keyword}, '%')
                  OR path LIKE CONCAT('%', #{keyword}, '%')
                  OR trace_id LIKE CONCAT('%', #{keyword}, '%'))
              </if>
              <if test="module != null and module != ''">
                AND module = #{module}
              </if>
              <if test="action != null and action != ''">
                AND action = #{action}
              </if>
              <if test="traceId != null and traceId != ''">
                AND trace_id = #{traceId}
              </if>
              <if test="startTime != null">
                AND operation_at &gt;= #{startTime}
              </if>
              <if test="endTime != null">
                AND operation_at &lt;= #{endTime}
              </if>
            </where>
            ORDER BY operation_at DESC, id DESC
            LIMIT #{size} OFFSET #{offset}
            </script>
            """)
    List<SysOperationLogEntity> selectOperationLogs(
            @Param("keyword") String keyword,
            @Param("module") String module,
            @Param("action") String action,
            @Param("traceId") String traceId,
            @Param("startTime") LocalDateTime startTime,
            @Param("endTime") LocalDateTime endTime,
            @Param("size") long size,
            @Param("offset") long offset
    );

    @Select("""
            <script>
            SELECT COUNT(*) FROM sys_operation_log
            <where>
              <if test="keyword != null and keyword != ''">
                AND (username LIKE CONCAT('%', #{keyword}, '%')
                  OR module LIKE CONCAT('%', #{keyword}, '%')
                  OR action LIKE CONCAT('%', #{keyword}, '%')
                  OR path LIKE CONCAT('%', #{keyword}, '%')
                  OR trace_id LIKE CONCAT('%', #{keyword}, '%'))
              </if>
              <if test="module != null and module != ''">
                AND module = #{module}
              </if>
              <if test="action != null and action != ''">
                AND action = #{action}
              </if>
              <if test="traceId != null and traceId != ''">
                AND trace_id = #{traceId}
              </if>
              <if test="startTime != null">
                AND operation_at &gt;= #{startTime}
              </if>
              <if test="endTime != null">
                AND operation_at &lt;= #{endTime}
              </if>
            </where>
            </script>
            """)
    long countOperationLogs(
            @Param("keyword") String keyword,
            @Param("module") String module,
            @Param("action") String action,
            @Param("traceId") String traceId,
            @Param("startTime") LocalDateTime startTime,
            @Param("endTime") LocalDateTime endTime
    );
}
