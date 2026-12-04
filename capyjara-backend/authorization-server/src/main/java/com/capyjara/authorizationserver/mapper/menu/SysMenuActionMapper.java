package com.capyjara.authorizationserver.mapper.menu;

import java.util.List;
import com.capyjara.authorizationserver.entity.menu.MenuActionRecord;
import org.apache.ibatis.annotations.Param;

public interface SysMenuActionMapper {
    List<MenuActionRecord> selectAllActive();
    List<Integer> selectActionIds(@Param("menuId") int menuId);
    List<MenuActionRecord> selectByMenuId(@Param("menuId") int menuId);
    int softDeleteByIds(@Param("menuId") int menuId, @Param("ids") List<Integer> ids,
            @Param("actorId") int actorId);
    int insertAction(@Param("menuId") int menuId, @Param("actionId") int actionId, @Param("actorId") int actorId);
}
