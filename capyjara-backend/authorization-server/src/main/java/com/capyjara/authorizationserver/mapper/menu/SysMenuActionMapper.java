package com.capyjara.authorizationserver.mapper.menu;

import java.util.List;
import org.apache.ibatis.annotations.Param;

public interface SysMenuActionMapper {
    List<Integer> selectActionIds(@Param("menuId") int menuId);
    int softDeleteByMenuId(@Param("menuId") int menuId, @Param("actorId") int actorId);
    int insertAction(@Param("menuId") int menuId, @Param("actionId") int actionId, @Param("actorId") int actorId);
}
