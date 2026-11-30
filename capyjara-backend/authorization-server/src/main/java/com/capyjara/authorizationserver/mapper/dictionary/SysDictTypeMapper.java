package com.capyjara.authorizationserver.mapper.dictionary;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.capyjara.authorizationserver.entity.dictionary.SysDictTypeEntity;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

public interface SysDictTypeMapper extends BaseMapper<SysDictTypeEntity> {

    @Select("SELECT * FROM sys_dict_type WHERE id = #{id} AND delete_flag = 'NO' FOR UPDATE")
    SysDictTypeEntity selectActiveByIdForUpdate(@Param("id") int id);

    @Update("""
            UPDATE sys_dict_type
            SET delete_flag = NULL,
                delete_at = CURRENT_TIMESTAMP(3),
                update_by = #{actorId},
                update_at = CURRENT_TIMESTAMP(3)
            WHERE id = #{id} AND delete_flag = 'NO'
            """)
    int softDeleteById(@Param("id") int id, @Param("actorId") int actorId);
}
