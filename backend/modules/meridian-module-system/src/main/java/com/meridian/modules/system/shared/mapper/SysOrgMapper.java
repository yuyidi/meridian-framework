package com.meridian.modules.system.shared.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.meridian.modules.system.shared.entity.SysOrgEntity;
import com.meridian.modules.system.shared.model.DataScopeContext;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

public interface SysOrgMapper extends BaseMapper<SysOrgEntity> {
    @Select("""
            SELECT o.*
            FROM sys_org o
            JOIN sys_user u ON u.id = #{userId}
            WHERE u.org_id = o.id
              AND u.deleted = 0
              AND u.status = 1
              AND o.deleted = 0
              AND o.status = 1
            LIMIT 1
            """)
    SysOrgEntity selectActiveUserOrganization(Long userId);

    @Select("""
            SELECT * FROM sys_org
            WHERE deleted = 0
            ORDER BY sort, id
            """)
    List<SysOrgEntity> selectAll();

    @Select("""
            <script>
            SELECT o.*
            FROM sys_org o
            WHERE o.deleted = 0
            <if test="scope.scope.name() == 'ORG_AND_CHILDREN'">
              AND o.path LIKE CONCAT(
                REPLACE(REPLACE(REPLACE(#{scope.orgPath}, '|', '||'), '%', '|%'), '_', '|_'),
                '%'
              ) ESCAPE '|'
            </if>
            <if test="scope.scope.name() == 'ORG_ONLY'">
              AND o.id = #{scope.orgId}
            </if>
            <if test="scope.scope.name() == 'SELF'">
              AND o.id = #{scope.orgId}
            </if>
            ORDER BY o.sort, o.id
            </script>
            """)
    List<SysOrgEntity> selectAllInScope(@Param("scope") DataScopeContext scope);

    @Select("SELECT * FROM sys_org WHERE parent_id = #{parentId} AND deleted = 0")
    List<SysOrgEntity> selectByParentId(Long parentId);

    @Select("SELECT COUNT(*) FROM sys_user WHERE org_id = #{orgId} AND deleted = 0 AND status = 1")
    long countActiveUsers(Long orgId);
}
