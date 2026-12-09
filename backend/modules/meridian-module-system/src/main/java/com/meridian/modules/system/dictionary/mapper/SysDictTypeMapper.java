package com.meridian.modules.system.dictionary.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.meridian.modules.system.dictionary.entity.SysDictTypeEntity;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;

public interface SysDictTypeMapper extends BaseMapper<SysDictTypeEntity> {
    @Select("""
            SELECT *
            FROM sys_dict_type
            WHERE deleted = 0 AND status = 1 AND code = #{code}
            LIMIT 1
            """)
    SysDictTypeEntity selectActiveByCode(@Param("code") String code);

    @Select("""
            <script>
            SELECT
              t.*,
              (
                SELECT COUNT(*)
                FROM sys_dict_item item
                WHERE item.type_id = t.id AND item.deleted = 0
              ) AS item_count
            FROM sys_dict_type t
            WHERE t.deleted = 0
            <if test="status != null">AND t.status = #{status}</if>
            <if test="keyword != null and keyword != ''">
              AND (t.code LIKE CONCAT('%', #{keyword}, '%')
                OR t.name LIKE CONCAT('%', #{keyword}, '%'))
            </if>
            ORDER BY t.id DESC
            </script>
            """)
    IPage<SysDictTypeEntity> selectDictTypes(
            Page<SysDictTypeEntity> page,
            @Param("keyword") String keyword,
            @Param("status") Integer status
    );

    @Select("""
            SELECT *
            FROM sys_dict_type
            WHERE id = #{id} AND deleted = 0
            FOR UPDATE
            """)
    SysDictTypeEntity selectByIdForUpdate(@Param("id") Long id);

    @Select("""
            <script>
            SELECT COUNT(*)
            FROM sys_dict_type
            WHERE deleted = 0 AND code = #{code}
            <if test="excludingId != null">AND id &lt;&gt; #{excludingId}</if>
            </script>
            """)
    long countDuplicateCode(
            @Param("code") String code,
            @Param("excludingId") Long excludingId
    );

    @Update("""
            UPDATE sys_dict_item
            SET deleted = 1,
                delete_token = id,
                updated_by = #{operatorId},
                updated_at = #{updatedAt}
            WHERE type_id = #{typeId} AND deleted = 0
            """)
    int logicalDeleteItemsByTypeId(
            @Param("typeId") Long typeId,
            @Param("operatorId") Long operatorId,
            @Param("updatedAt") LocalDateTime updatedAt
    );

    @Update("""
            UPDATE sys_dict_type
            SET deleted = 1,
                delete_token = #{id},
                updated_by = #{operatorId},
                updated_at = #{updatedAt}
            WHERE id = #{id} AND deleted = 0
            """)
    int logicalDeleteById(
            @Param("id") Long id,
            @Param("operatorId") Long operatorId,
            @Param("updatedAt") LocalDateTime updatedAt
    );
}
