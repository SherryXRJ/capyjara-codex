package com.capyjara.authorizationserver.dto.role;

import java.util.List;

import com.capyjara.authorizationserver.entity.role.SysRoleEntity;
import com.capyjara.authorizationserver.dto.role.RoleRequests.PageGrant;

public final class RoleResponses {
    private RoleResponses() {}

    public record RoleResponse(Integer id, String userType, String roleCode, String roleName,
            String description, String roleStatus) {
        public static RoleResponse from(SysRoleEntity entity) {
            return new RoleResponse(entity.getId(), entity.getUserType(), entity.getRoleCode(),
                    entity.getRoleName(), entity.getDescription(), entity.getRoleStatus());
        }
    }

    public record AuthorizationResponse(List<PageGrant> grants) {
        public AuthorizationResponse {
            grants = List.copyOf(grants);
        }
    }

    public record ActionOption(Integer menuActionId, Integer actionId, String actionCode, String actionName) {}

    public record MenuOption(Integer id, Integer parentId, String menuName, String menuType,
            List<ActionOption> actions) {
        public MenuOption {
            actions = List.copyOf(actions);
        }
    }
}
