package com.capyjara.authorizationserver.mapper.role;

import org.apache.ibatis.annotations.Param;
import java.util.List;

public interface SysUserRoleMapper {
    List<Integer> selectRoleIds(@Param("userType") String userType, @Param("userId") int userId);

    int insertRole(@Param("userType") String userType, @Param("userId") int userId,
            @Param("roleId") int roleId, @Param("actorId") int actorId);

    int softDeleteSelected(@Param("userType") String userType, @Param("userId") int userId,
            @Param("roleIds") List<Integer> roleIds, @Param("actorId") int actorId);

    int softDeleteByRoleId(@Param("roleId") int roleId, @Param("actorId") int actorId);
}
