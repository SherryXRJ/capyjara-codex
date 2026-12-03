package com.capyjara.authorizationserver.dto.permission;

import com.capyjara.authorizationserver.entity.permission.SysPermissionActionEntity;

public final class PermissionActionResponses {

    private PermissionActionResponses() {}

    public record PermissionActionResponse(
            Integer id,
            String actionCode,
            String actionName,
            String description,
            Integer sortOrder,
            String builtInFlag) {

        public static PermissionActionResponse from(SysPermissionActionEntity entity) {
            return new PermissionActionResponse(
                    entity.getId(), entity.getActionCode(), entity.getActionName(), entity.getDescription(),
                    entity.getSortOrder(), entity.getBuiltInFlag());
        }
    }
}
