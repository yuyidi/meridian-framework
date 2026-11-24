package com.meridian.modules.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.meridian.modules.system.entity.SysOrgEntity;
import org.apache.ibatis.annotations.Select;

import java.util.List;

public interface SysOrgMapper extends BaseMapper<SysOrgEntity> {
    @Select("""
            SELECT * FROM sys_org
            WHERE deleted = 0
            ORDER BY sort, id
            """)
    List<SysOrgEntity> selectAll();

    @Select("SELECT * FROM sys_org WHERE parent_id = #{parentId} AND deleted = 0")
    List<SysOrgEntity> selectByParentId(Long parentId);

    @Select("SELECT COUNT(*) FROM sys_user WHERE org_id = #{orgId} AND deleted = 0 AND status = 1")
    long countActiveUsers(Long orgId);
}
