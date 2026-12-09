package com.meridian.modules.system.operationlog.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.meridian.modules.system.operationlog.entity.SysOperationLogEntity;
import com.meridian.modules.system.shared.model.DataScopeContext;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

public interface SysOperationLogMapper extends BaseMapper<SysOperationLogEntity> {
    @Select("""
            <script>
            SELECT ol.* FROM sys_operation_log ol
            LEFT JOIN sys_user u ON u.id = ol.user_id
            LEFT JOIN sys_org o ON o.id = u.org_id
            <where>
              <if test="keyword != null and keyword != ''">
                AND (ol.username LIKE CONCAT('%', #{keyword}, '%')
                  OR ol.module LIKE CONCAT('%', #{keyword}, '%')
                  OR ol.action LIKE CONCAT('%', #{keyword}, '%')
                  OR ol.path LIKE CONCAT('%', #{keyword}, '%')
                  OR ol.trace_id LIKE CONCAT('%', #{keyword}, '%'))
              </if>
              <if test="module != null and module != ''">
                AND ol.module = #{module}
              </if>
              <if test="action != null and action != ''">
                AND ol.action = #{action}
              </if>
              <if test="traceId != null and traceId != ''">
                AND ol.trace_id = #{traceId}
              </if>
              <if test="startTime != null">
                AND ol.operation_at &gt;= #{startTime}
              </if>
              <if test="endTime != null">
                AND ol.operation_at &lt;= #{endTime}
              </if>
              <if test="scope.scope.name() != 'ALL'">
                AND ol.user_id IS NOT NULL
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
                AND ol.user_id = #{scope.userId}
              </if>
            </where>
            ORDER BY ol.operation_at DESC, ol.id DESC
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
            @Param("scope") DataScopeContext scope,
            @Param("size") long size,
            @Param("offset") long offset
    );

    @Select("""
            <script>
            SELECT COUNT(*) FROM sys_operation_log ol
            LEFT JOIN sys_user u ON u.id = ol.user_id
            LEFT JOIN sys_org o ON o.id = u.org_id
            <where>
              <if test="keyword != null and keyword != ''">
                AND (ol.username LIKE CONCAT('%', #{keyword}, '%')
                  OR ol.module LIKE CONCAT('%', #{keyword}, '%')
                  OR ol.action LIKE CONCAT('%', #{keyword}, '%')
                  OR ol.path LIKE CONCAT('%', #{keyword}, '%')
                  OR ol.trace_id LIKE CONCAT('%', #{keyword}, '%'))
              </if>
              <if test="module != null and module != ''">
                AND ol.module = #{module}
              </if>
              <if test="action != null and action != ''">
                AND ol.action = #{action}
              </if>
              <if test="traceId != null and traceId != ''">
                AND ol.trace_id = #{traceId}
              </if>
              <if test="startTime != null">
                AND ol.operation_at &gt;= #{startTime}
              </if>
              <if test="endTime != null">
                AND ol.operation_at &lt;= #{endTime}
              </if>
              <if test="scope.scope.name() != 'ALL'">
                AND ol.user_id IS NOT NULL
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
                AND ol.user_id = #{scope.userId}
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
            @Param("endTime") LocalDateTime endTime,
            @Param("scope") DataScopeContext scope
    );
}
