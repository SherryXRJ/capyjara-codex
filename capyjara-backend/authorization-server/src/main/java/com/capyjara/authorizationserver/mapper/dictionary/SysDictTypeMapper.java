package com.capyjara.authorizationserver.mapper.dictionary;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.capyjara.authorizationserver.entity.dictionary.SysDictTypeEntity;
import org.apache.ibatis.annotations.Param;

public interface SysDictTypeMapper extends BaseMapper<SysDictTypeEntity> {

    int softDeleteById(@Param("id") int id, @Param("actorId") int actorId);
}
