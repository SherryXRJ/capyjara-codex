package com.capyjara.authorizationserver.mapper.dictionary;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.capyjara.authorizationserver.entity.dictionary.SysDictValueEntity;
import org.apache.ibatis.annotations.Param;

public interface SysDictValueMapper extends BaseMapper<SysDictValueEntity> {

    int softDeleteById(
            @Param("id") int id,
            @Param("dictTypeId") int dictTypeId,
            @Param("actorId") int actorId);
}
