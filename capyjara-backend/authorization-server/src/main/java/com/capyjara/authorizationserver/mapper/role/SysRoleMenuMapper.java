package com.capyjara.authorizationserver.mapper.role;

import org.apache.ibatis.annotations.Param;

public interface SysRoleMenuMapper {
    long countByMenuId(@Param("menuId") int menuId);
}
