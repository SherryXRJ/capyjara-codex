package com.capyjara.authorizationserver.dto.role;

import java.util.List;

import com.capyjara.common.web.api.page.PageQuery;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Null;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public final class RoleRequests {
    private RoleRequests() {}

    public static class RoleQuery extends PageQuery {
        @NotBlank @Pattern(regexp = "WEB|CLIENT")
        private String userType = "WEB";
        @Size(max = 64)
        private String roleCode;
        @Size(max = 64)
        private String roleName;
        @Pattern(regexp = "ENABLED|DISABLED")
        private String roleStatus;

        public String getUserType() {
            return userType;
        }
        public void setUserType(String userType) {
            this.userType = userType;
        }
        public String getRoleCode() {
            return roleCode;
        }
        public void setRoleCode(String roleCode) {
            this.roleCode = roleCode;
        }
        public String getRoleName() {
            return roleName;
        }
        public void setRoleName(String roleName) {
            this.roleName = roleName;
        }
        public String getRoleStatus() {
            return roleStatus;
        }
        public void setRoleStatus(String roleStatus) {
            this.roleStatus = roleStatus;
        }
    }

    public record CreateRoleRequest(
            @NotBlank @Pattern(regexp = "WEB|CLIENT") String userType,
            @NotBlank @Size(max = 64) @Pattern(regexp = "[a-z][a-z0-9_]*") String roleCode,
            @NotBlank @Size(max = 64) String roleName,
            @Size(max = 255) String description) {}

    public record UpdateRoleRequest(
            @NotBlank @Size(max = 64) @Pattern(regexp = "[a-z][a-z0-9_]*") String roleCode,
            @NotBlank @Size(max = 64) String roleName,
            @Size(max = 255) String description,
            @Null String userType) {}

    public record RoleStatusRequest(@NotBlank @Pattern(regexp = "ENABLED|DISABLED") String roleStatus) {}

    public record PageGrant(
            @NotNull @Positive Integer menuId,
            @NotNull @Size(max = 100) List<@NotNull @Positive Integer> menuActionIds) {}

    public record ReplaceAuthorizationRequest(@NotNull @Size(max = 500) List<@NotNull @Valid PageGrant> grants) {}
}
