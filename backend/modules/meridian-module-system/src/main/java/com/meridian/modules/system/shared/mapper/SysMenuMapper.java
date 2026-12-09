package com.meridian.modules.system.shared.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.meridian.modules.system.shared.entity.SysMenuEntity;
import org.apache.ibatis.annotations.Param;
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

    @Select("""
            SELECT * FROM sys_menu
            WHERE deleted = 0
            ORDER BY sort, id
            """)
    List<SysMenuEntity> selectExistingMenus();

    @Select("""
            <script>
            SELECT COUNT(*) FROM sys_menu
            WHERE route_path = #{routePath} AND deleted = 0
            <if test="excludingId != null">AND id &lt;&gt; #{excludingId}</if>
            </script>
            """)
    long countDuplicateRoutePath(@Param("routePath") String routePath,
            @Param("excludingId") Long excludingId);

    @Select("""
            <script>
            SELECT COUNT(*) FROM sys_menu
            WHERE permission = #{permission} AND deleted = 0
            <if test="excludingId != null">AND id &lt;&gt; #{excludingId}</if>
            </script>
            """)
    long countDuplicatePermission(@Param("permission") String permission,
            @Param("excludingId") Long excludingId);

    @Select("""
            SELECT COUNT(*) FROM sys_menu
            WHERE parent_id = #{menuId} AND deleted = 0
            """)
    long countChildren(@Param("menuId") Long menuId);

    @Select("""
            SELECT COUNT(*) FROM sys_role_menu WHERE menu_id = #{menuId}
            """)
    long countRoleAssignments(@Param("menuId") Long menuId);
}
