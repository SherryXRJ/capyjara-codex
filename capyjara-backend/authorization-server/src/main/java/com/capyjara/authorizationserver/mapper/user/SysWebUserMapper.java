package com.capyjara.authorizationserver.mapper.user;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.capyjara.authorizationserver.entity.user.SysWebUserEntity;
import org.apache.ibatis.annotations.Param;

public interface SysWebUserMapper extends BaseMapper<SysWebUserEntity> {
    boolean existsActiveById(@Param("id") int id);

    int touchActiveById(@Param("id") int id, @Param("actorId") int actorId);
}
