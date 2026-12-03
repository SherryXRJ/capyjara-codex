package com.capyjara.authorizationserver.mapper.menu;

import java.util.List;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.capyjara.authorizationserver.entity.menu.SysMenuEntity;
import org.apache.ibatis.annotations.Param;

public interface SysMenuMapper extends BaseMapper<SysMenuEntity> {

    List<SysMenuEntity> selectActiveByUserType(@Param("userType") String userType);

    int updateDetails(@Param("menu") SysMenuEntity menu);

    int updateStatus(@Param("id") int id, @Param("status") String status, @Param("actorId") int actorId);

    int softDelete(@Param("id") int id, @Param("actorId") int actorId);
}
