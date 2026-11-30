package com.capyjara.authorizationserver.mapper.dictionary;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.capyjara.authorizationserver.entity.dictionary.SysDictValueEntity;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

public interface SysDictValueMapper extends BaseMapper<SysDictValueEntity> {

    @Select("""
            SELECT * FROM sys_dict_value
            WHERE id = #{id} AND dict_type_id = #{dictTypeId} AND delete_flag = 'NO'
            FOR UPDATE
            """)
    SysDictValueEntity selectActiveByIdForUpdate(
            @Param("id") int id, @Param("dictTypeId") int dictTypeId);

    @Update("""
            UPDATE sys_dict_value
            SET delete_flag = NULL,
                delete_at = CURRENT_TIMESTAMP(3),
                update_by = #{actorId},
                update_at = CURRENT_TIMESTAMP(3)
            WHERE id = #{id} AND dict_type_id = #{dictTypeId} AND delete_flag = 'NO'
            """)
    int softDeleteById(
            @Param("id") int id,
            @Param("dictTypeId") int dictTypeId,
            @Param("actorId") int actorId);
}
