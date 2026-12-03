package com.capyjara.authorizationserver.repository.menu;

import java.util.List;

import com.capyjara.authorizationserver.entity.menu.SysMenuEntity;
import com.capyjara.authorizationserver.entity.permission.SysPermissionActionEntity;
import com.capyjara.authorizationserver.mapper.menu.MenuSchemaMapper;
import com.capyjara.authorizationserver.mapper.menu.SysMenuActionMapper;
import com.capyjara.authorizationserver.mapper.menu.SysMenuMapper;
import com.capyjara.authorizationserver.mapper.permission.SysPermissionActionMapper;
import com.capyjara.authorizationserver.mapper.role.SysRoleMenuMapper;
import org.springframework.stereotype.Repository;

@Repository
public class MenuRepository {
    private final SysMenuMapper menuMapper;
    private final SysMenuActionMapper menuActionMapper;
    private final SysPermissionActionMapper actionMapper;
    private final SysRoleMenuMapper roleMenuMapper;
    private final MenuSchemaMapper schemaMapper;

    public MenuRepository(SysMenuMapper menuMapper, SysMenuActionMapper menuActionMapper,
            SysPermissionActionMapper actionMapper, SysRoleMenuMapper roleMenuMapper, MenuSchemaMapper schemaMapper) {
        this.menuMapper = menuMapper;
        this.menuActionMapper = menuActionMapper;
        this.actionMapper = actionMapper;
        this.roleMenuMapper = roleMenuMapper;
        this.schemaMapper = schemaMapper;
    }

    public List<SysMenuEntity> findAll(String userType) {
        return menuMapper.selectActiveByUserType(userType);
    }

    public SysMenuEntity findById(int id) {
        return menuMapper.selectById(id);
    }

    public int insert(SysMenuEntity menu) {
        return menuMapper.insert(menu);
    }

    public int update(SysMenuEntity menu) {
        return menuMapper.updateDetails(menu);
    }

    public int updateStatus(int id, String status, int actorId) {
        return menuMapper.updateStatus(id, status, actorId);
    }

    public int softDelete(int id, int actorId) {
        return menuMapper.softDelete(id, actorId);
    }

    public List<Integer> findActionIds(int menuId) {
        return menuActionMapper.selectActionIds(menuId);
    }

    public SysPermissionActionEntity findAction(int id) {
        return actionMapper.selectById(id);
    }

    public boolean hasRoleGrant(int menuId) {
        return schemaMapper.roleMenuTableExists() && roleMenuMapper.countByMenuId(menuId) > 0;
    }

    public void replaceActions(int menuId, List<Integer> actionIds, int actorId) {
        menuActionMapper.softDeleteByMenuId(menuId, actorId);
        actionIds.forEach(actionId -> menuActionMapper.insertAction(menuId, actionId, actorId));
    }
}
