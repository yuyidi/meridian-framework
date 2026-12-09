package com.meridian.modules.system.shared.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.meridian.modules.system.shared.entity.SysRoleEntity;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.Collection;
import java.util.List;

public interface SysRoleMapper extends BaseMapper<SysRoleEntity> {
    @Select("""
            SELECT r.data_scope
            FROM sys_role r
            JOIN sys_user_role ur ON ur.role_id = r.id
            JOIN sys_user u ON u.id = ur.user_id
            WHERE ur.user_id = #{userId}
              AND r.deleted = 0
              AND r.status = 1
              AND u.deleted = 0
              AND u.status = 1
            """)
    List<Integer> selectActiveDataScopes(Long userId);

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
            SELECT DISTINCT r.code FROM sys_role r
            JOIN sys_user_role ur ON ur.role_id = r.id
            JOIN sys_user u ON u.id = ur.user_id
            WHERE ur.user_id = #{userId}
              AND r.deleted = 0 AND r.status = 1
              AND u.deleted = 0
            ORDER BY r.code
            """)
    List<String> selectRoleCodesIgnoringUserStatus(Long userId);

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

    @Select("""
            <script>
            SELECT COUNT(*) FROM sys_role
            WHERE code = #{code} AND deleted = 0
            <if test="excludingId != null">AND id &lt;&gt; #{excludingId}</if>
            </script>
            """)
    long countDuplicateCode(@Param("code") String code, @Param("excludingId") Long excludingId);

    @Select("""
            SELECT COUNT(*) FROM sys_user_role ur
            JOIN sys_user u ON u.id = ur.user_id
            WHERE ur.role_id = #{roleId}
              AND u.deleted = 0 AND u.status = 1
            """)
    long countActiveAssignedUsers(Long roleId);

    @Delete("DELETE FROM sys_role_menu WHERE role_id = #{roleId}")
    int deleteMenuLinks(Long roleId);

    @Update("""
            UPDATE sys_role
            SET deleted = 1,
                code = #{tombstoneCode},
                remark = #{originalCode}
            WHERE id = #{roleId} AND deleted = 0
            """)
    int deleteRoleWithTombstonedCode(
            @Param("roleId") Long roleId,
            @Param("tombstoneCode") String tombstoneCode,
            @Param("originalCode") String originalCode);
}
