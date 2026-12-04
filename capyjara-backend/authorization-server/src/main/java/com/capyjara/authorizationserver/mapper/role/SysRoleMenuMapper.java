package com.capyjara.authorizationserver.mapper.role;

import org.apache.ibatis.annotations.Param;
import java.util.List;
import com.capyjara.authorizationserver.entity.role.RoleMenuRecord;

public interface SysRoleMenuMapper {
    long countByMenuId(@Param("menuId") int menuId);

    List<RoleMenuRecord> selectByRoleId(@Param("roleId") int roleId);

    int insertMenu(@Param("roleId") int roleId, @Param("menuId") int menuId, @Param("actorId") int actorId);

    int softDeleteByRoleId(@Param("roleId") int roleId, @Param("actorId") int actorId);
}
