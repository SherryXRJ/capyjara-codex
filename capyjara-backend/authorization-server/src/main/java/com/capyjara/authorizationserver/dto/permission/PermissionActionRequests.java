package com.capyjara.authorizationserver.dto.permission;

import com.capyjara.common.web.api.page.PageQuery;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public final class PermissionActionRequests {

    private PermissionActionRequests() {}

    public static class PermissionActionQuery extends PageQuery {

        @Size(max = 32)
        private String actionCode;

        @Size(max = 64)
        private String actionName;

        public String getActionCode() { return actionCode; }
        public void setActionCode(String actionCode) { this.actionCode = actionCode; }
        public String getActionName() { return actionName; }
        public void setActionName(String actionName) { this.actionName = actionName; }
    }

    public record CreatePermissionActionRequest(
            @NotBlank @Size(max = 32) String actionCode,
            @NotBlank @Size(max = 64) String actionName,
            @Size(max = 255) String description,
            @NotNull @PositiveOrZero Integer sortOrder) {}

    public record UpdatePermissionActionRequest(
            @NotBlank @Size(max = 64) String actionName,
            @Size(max = 255) String description,
            @NotNull @PositiveOrZero Integer sortOrder) {}
}
