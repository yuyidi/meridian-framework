package com.meridian.modules.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.meridian.modules.system.entity.SysUserEntity;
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
}
