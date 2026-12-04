package com.capyjara.authorizationserver.mapper.role;

import org.apache.ibatis.annotations.Param;

public interface SysUserRoleMapper {
    int softDeleteByRoleId(@Param("roleId") int roleId, @Param("actorId") int actorId);
}
