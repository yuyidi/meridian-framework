package com.meridian.modules.system.role.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.meridian.modules.system.role.entity.SysRoleMenuEntity;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

public interface SysRoleMenuMapper extends BaseMapper<SysRoleMenuEntity> {
    @Select("""
            SELECT rm.menu_id FROM sys_role_menu rm
            JOIN sys_menu m ON m.id = rm.menu_id
            WHERE rm.role_id = #{roleId}
              AND m.deleted = 0 AND m.status = 1
            ORDER BY m.sort, m.id
            """)
    List<Long> selectMenuIdsByRoleId(Long roleId);

    @Delete("DELETE FROM sys_role_menu WHERE role_id = #{roleId}")
    int deleteByRoleId(Long roleId);

    @Insert("INSERT INTO sys_role_menu(id, role_id, menu_id) VALUES (#{id}, #{roleId}, #{menuId})")
    int insertAssignedMenu(@Param("id") Long id, @Param("roleId") Long roleId, @Param("menuId") Long menuId);
}
