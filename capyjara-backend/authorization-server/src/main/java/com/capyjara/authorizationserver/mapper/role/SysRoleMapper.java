package com.capyjara.authorizationserver.mapper.role;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.capyjara.authorizationserver.entity.role.SysRoleEntity;
import org.apache.ibatis.annotations.Param;

public interface SysRoleMapper extends BaseMapper<SysRoleEntity> {
    Page<SysRoleEntity> selectPageByCondition(
            Page<SysRoleEntity> page,
            @Param("userType") String userType,
            @Param("roleCode") String roleCode,
            @Param("roleName") String roleName,
            @Param("roleStatus") String roleStatus);

    long countByCode(@Param("userType") String userType, @Param("roleCode") String roleCode,
            @Param("excludedId") Integer excludedId);

    int updateDetails(@Param("role") SysRoleEntity role);

    int touch(@Param("id") int id, @Param("actorId") int actorId);

    int updateStatus(@Param("id") int id, @Param("status") String status, @Param("actorId") int actorId);

    int softDelete(@Param("id") int id, @Param("actorId") int actorId);
}
