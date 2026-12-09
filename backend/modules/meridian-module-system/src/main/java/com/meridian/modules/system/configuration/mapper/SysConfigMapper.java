package com.meridian.modules.system.configuration.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.meridian.modules.system.configuration.entity.SysConfigEntity;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

public interface SysConfigMapper extends BaseMapper<SysConfigEntity> {
    @Select("""
            SELECT * FROM sys_config
            ORDER BY id
            """)
    List<SysConfigEntity> selectAll();

    @Select("""
            <script>
            SELECT * FROM sys_config
            WHERE config_key IN
            <foreach collection="configKeys" item="configKey" separator="," open="(" close=")">
                #{configKey}
            </foreach>
            </script>
            """)
    List<SysConfigEntity> selectByConfigKeys(@Param("configKeys") List<String> configKeys);
}
