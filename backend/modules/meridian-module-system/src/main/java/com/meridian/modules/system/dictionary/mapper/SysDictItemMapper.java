package com.meridian.modules.system.dictionary.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.meridian.modules.system.dictionary.entity.SysDictItemEntity;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.List;

public interface SysDictItemMapper extends BaseMapper<SysDictItemEntity> {
    @Select("""
            SELECT i.*
            FROM sys_dict_item i
            WHERE i.deleted = 0 AND i.type_id = #{typeId} AND i.status = 1
            ORDER BY i.sort ASC, i.id ASC
            """)
    List<SysDictItemEntity> selectEnabledOptions(@Param("typeId") Long typeId);

    @Select("""
            <script>
            SELECT i.*
            FROM sys_dict_item i
            WHERE i.deleted = 0 AND i.type_id = #{typeId}
            <if test="status != null">AND i.status = #{status}</if>
            <if test="keyword != null and keyword != ''">
              AND (i.label LIKE CONCAT('%', #{keyword}, '%')
                OR i.value LIKE CONCAT('%', #{keyword}, '%'))
            </if>
            ORDER BY i.sort ASC, i.id ASC
            </script>
            """)
    IPage<SysDictItemEntity> selectDictItems(
            Page<SysDictItemEntity> page,
            @Param("typeId") Long typeId,
            @Param("keyword") String keyword,
            @Param("status") Integer status
    );

    @Select("""
            <script>
            SELECT COUNT(*)
            FROM sys_dict_item
            WHERE deleted = 0 AND type_id = #{typeId} AND value = #{value}
            <if test="excludingId != null">AND id &lt;&gt; #{excludingId}</if>
            </script>
            """)
    long countDuplicateValue(
            @Param("typeId") Long typeId,
            @Param("value") String value,
            @Param("excludingId") Long excludingId
    );

    @Update("""
            UPDATE sys_dict_item
            SET deleted = 1,
                delete_token = #{id},
                updated_by = #{operatorId},
                updated_at = #{updatedAt}
            WHERE id = #{id} AND type_id = #{typeId} AND deleted = 0
            """)
    int logicalDeleteById(
            @Param("id") Long id,
            @Param("typeId") Long typeId,
            @Param("operatorId") Long operatorId,
            @Param("updatedAt") LocalDateTime updatedAt
    );
}
