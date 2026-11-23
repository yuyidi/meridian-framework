package com.meridian.modules.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.meridian.modules.system.entity.SysMenuEntity;
import org.apache.ibatis.annotations.Select;

import java.util.List;

public interface SysMenuMapper extends BaseMapper<SysMenuEntity> {
    @Select("""
            SELECT DISTINCT m.* FROM sys_menu m
            JOIN sys_role_menu rm ON rm.menu_id = m.id
            JOIN sys_role r ON r.id = rm.role_id
            JOIN sys_user_role ur ON ur.role_id = r.id
            JOIN sys_user u ON u.id = ur.user_id
            WHERE ur.user_id = #{userId}
              AND m.deleted = 0 AND m.status = 1 AND m.visible = 1
              AND r.deleted = 0 AND r.status = 1
              AND u.deleted = 0 AND u.status = 1
            ORDER BY m.sort, m.id
            """)
    List<SysMenuEntity> selectUserMenus(Long userId);

    @Select("""
            SELECT * FROM sys_menu
            WHERE deleted = 0 AND status = 1 AND visible = 1
            ORDER BY sort, id
            """)
    List<SysMenuEntity> selectVisibleNavigationMenus();

    @Select("""
            SELECT * FROM sys_menu
            WHERE deleted = 0 AND status = 1
            ORDER BY sort, id
            """)
    List<SysMenuEntity> selectAdministrationMenus();

    @Select("""
            SELECT id FROM sys_menu
            WHERE deleted = 0 AND status = 1 AND visible = 1
            """)
    List<Long> selectNavigationMenuIds();

    @Select("""
            SELECT DISTINCT m.permission FROM sys_menu m
            JOIN sys_role_menu rm ON rm.menu_id = m.id
            JOIN sys_role r ON r.id = rm.role_id
            JOIN sys_user_role ur ON ur.role_id = r.id
            JOIN sys_user u ON u.id = ur.user_id
            WHERE ur.user_id = #{userId}
              AND m.deleted = 0 AND m.status = 1 AND m.permission IS NOT NULL
              AND r.deleted = 0 AND r.status = 1
              AND u.deleted = 0 AND u.status = 1
            ORDER BY m.permission
            """)
    List<String> selectUserPermissions(Long userId);

    @Select("""
            SELECT permission FROM sys_menu
            WHERE deleted = 0 AND status = 1 AND permission IS NOT NULL
            ORDER BY permission
            """)
    List<String> selectAllPermissions();
}
