package com.capyjara.authorizationserver.mapper.permission;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.capyjara.authorizationserver.entity.permission.SysPermissionActionEntity;
import org.apache.ibatis.annotations.Param;

public interface SysPermissionActionMapper extends BaseMapper<SysPermissionActionEntity> {

    IPage<SysPermissionActionEntity> selectPageByCondition(
            Page<SysPermissionActionEntity> page,
            @Param("actionCode") String actionCode,
            @Param("actionName") String actionName);

    long countByActionCode(
            @Param("actionCode") String actionCode,
            @Param("excludedActionId") Integer excludedActionId);

    SysPermissionActionEntity selectActiveByIdForUpdate(@Param("id") int id);

    long countActiveMenuReferences(@Param("actionId") int actionId);

    int updateActionDetails(
            @Param("id") int id,
            @Param("actionName") String actionName,
            @Param("description") String description,
            @Param("sortOrder") int sortOrder,
            @Param("actorId") int actorId);

    int softDeleteById(@Param("id") int id, @Param("actorId") int actorId);
}
