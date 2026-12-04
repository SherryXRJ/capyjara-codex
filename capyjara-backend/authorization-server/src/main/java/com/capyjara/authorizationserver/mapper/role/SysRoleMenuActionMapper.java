package com.capyjara.authorizationserver.mapper.role;

import org.apache.ibatis.annotations.Param;
import java.util.List;
import com.capyjara.authorizationserver.entity.role.RoleMenuActionRecord;

public interface SysRoleMenuActionMapper {
    List<RoleMenuActionRecord> selectByRoleMenuIds(@Param("ids") List<Integer> ids);

    int insertAction(@Param("roleMenuId") int roleMenuId, @Param("menuActionId") int menuActionId,
            @Param("actorId") int actorId);

    int softDeleteByMenuActionIds(@Param("ids") List<Integer> ids, @Param("actorId") int actorId);

    int softDeleteByRoleId(@Param("roleId") int roleId, @Param("actorId") int actorId);
}
