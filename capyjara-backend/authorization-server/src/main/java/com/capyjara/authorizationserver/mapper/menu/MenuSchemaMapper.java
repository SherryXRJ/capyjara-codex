package com.capyjara.authorizationserver.mapper.menu;

/**
 * Temporary bridge while the role module has not installed sys_role_menu.
 * Remove this mapper and its XML once that table is part of the required schema;
 * menu deletion must then check role grants directly through SysRoleMenuMapper.
 */
public interface MenuSchemaMapper {
    boolean roleMenuTableExists();
}
