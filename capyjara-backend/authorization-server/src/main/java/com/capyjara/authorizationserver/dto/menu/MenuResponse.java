package com.capyjara.authorizationserver.dto.menu;

import java.util.List;

import com.capyjara.authorizationserver.entity.menu.SysMenuEntity;

public record MenuResponse(
        Integer id, String userType, Integer parentId, String menuCode, String menuName,
        String menuType, String routeUrl, String permissionPrefix, String menuStatus,
        String icon, Integer sortOrder, List<MenuResponse> children) {

    public MenuResponse {
        children = List.copyOf(children);
    }

    public static MenuResponse from(SysMenuEntity entity, List<MenuResponse> children) {
        return new MenuResponse(entity.getId(), entity.getUserType(), entity.getParentId(),
                entity.getMenuCode(), entity.getMenuName(), entity.getMenuType(), entity.getRouteUrl(),
                entity.getPermissionPrefix(), entity.getMenuStatus(), entity.getIcon(),
                entity.getSortOrder(), children);
    }
}
