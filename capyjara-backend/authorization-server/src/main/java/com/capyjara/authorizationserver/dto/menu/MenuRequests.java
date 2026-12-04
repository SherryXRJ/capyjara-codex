package com.capyjara.authorizationserver.dto.menu;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Null;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public final class MenuRequests {
    private MenuRequests() {}

    public static class MenuQuery {
        @NotBlank @Pattern(regexp = "WEB|CLIENT")
        private String userType = "WEB";
        @Size(max = 64)
        private String menuName;
        @Pattern(regexp = "ENABLED|DISABLED")
        private String menuStatus;

        public String getUserType() {
            return userType;
        }
        public void setUserType(String userType) {
            this.userType = userType;
        }
        public String getMenuName() {
            return menuName;
        }
        public void setMenuName(String menuName) {
            this.menuName = menuName;
        }
        public String getMenuStatus() {
            return menuStatus;
        }
        public void setMenuStatus(String menuStatus) {
            this.menuStatus = menuStatus;
        }
    }

    public record CreateMenuRequest(
            @NotBlank @Pattern(regexp = "WEB|CLIENT") String userType,
            @Positive Integer parentId,
            @NotBlank @Size(max = 64) @Pattern(regexp = "[a-z][a-z0-9_]*") String menuCode,
            @NotBlank @Size(max = 64) String menuName,
            @NotBlank @Pattern(regexp = "DIRECTORY|PAGE") String menuType,
            @Size(max = 255) String routeUrl,
            @Size(max = 128) String permissionPrefix,
            @Size(max = 64) String icon,
            @NotNull @PositiveOrZero Integer sortOrder) {}

    public record UpdateMenuRequest(
            @Null(message = "上级目录创建后不可修改") Integer parentId,
            @NotBlank @Size(max = 64) @Pattern(regexp = "[a-z][a-z0-9_]*") String menuCode,
            @NotBlank @Size(max = 64) String menuName,
            @Size(max = 255) String routeUrl,
            @Size(max = 128) String permissionPrefix,
            @Size(max = 64) String icon,
            @NotNull @PositiveOrZero Integer sortOrder,
            @Null(message = "用户群体创建后不可修改") String userType,
            @Null(message = "菜单类型创建后不可修改") String menuType) {}

    public record MenuStatusRequest(@NotBlank @Pattern(regexp = "ENABLED|DISABLED") String menuStatus) {}

    public record MenuActionsRequest(
            @NotNull @Size(max = 100) java.util.List<@NotNull @Positive Integer> actionIds) {}
}
