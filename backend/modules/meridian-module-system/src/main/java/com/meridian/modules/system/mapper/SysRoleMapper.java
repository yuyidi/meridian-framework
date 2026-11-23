package com.meridian.modules.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.meridian.modules.system.entity.SysRoleEntity;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.Collection;
import java.util.List;

public interface SysRoleMapper extends BaseMapper<SysRoleEntity> {
    @Select("""
            SELECT DISTINCT r.code FROM sys_role r
            JOIN sys_user_role ur ON ur.role_id = r.id
            JOIN sys_user u ON u.id = ur.user_id
            WHERE ur.user_id = #{userId}
              AND r.deleted = 0 AND r.status = 1
              AND u.deleted = 0 AND u.status = 1
            ORDER BY r.code
            """)
    List<String> selectRoleCodes(Long userId);

    @Select("""
            SELECT * FROM sys_role
            WHERE deleted = 0 AND status = 1
            ORDER BY id
            """)
    List<SysRoleEntity> selectAdministrationRoles();

    @Select("""
            <script>
            SELECT * FROM sys_role
            WHERE deleted = 0 AND status = 1
              AND id IN
            <foreach collection="roleIds" item="roleId" open="(" separator="," close=")">
              #{roleId}
            </foreach>
            ORDER BY id
            </script>
            """)
    List<SysRoleEntity> selectActiveRolesByIds(@Param("roleIds") Collection<Long> roleIds);
}
