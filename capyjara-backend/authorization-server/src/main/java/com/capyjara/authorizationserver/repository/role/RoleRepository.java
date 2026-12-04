package com.capyjara.authorizationserver.repository.role;

import java.util.List;
import java.util.Map;
import java.util.LinkedHashMap;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.capyjara.authorizationserver.entity.role.SysRoleEntity;
import com.capyjara.authorizationserver.entity.role.RoleMenuRecord;
import com.capyjara.authorizationserver.entity.role.RoleMenuActionRecord;
import com.capyjara.authorizationserver.entity.menu.SysMenuEntity;
import com.capyjara.authorizationserver.entity.menu.MenuActionRecord;
import com.capyjara.authorizationserver.entity.permission.SysPermissionActionEntity;
import com.capyjara.authorizationserver.mapper.role.SysRoleMapper;
import com.capyjara.authorizationserver.mapper.role.SysRoleMenuMapper;
import com.capyjara.authorizationserver.mapper.role.SysRoleMenuActionMapper;
import com.capyjara.authorizationserver.mapper.role.SysUserRoleMapper;
import com.capyjara.authorizationserver.mapper.menu.SysMenuMapper;
import com.capyjara.authorizationserver.mapper.menu.SysMenuActionMapper;
import com.capyjara.authorizationserver.mapper.permission.SysPermissionActionMapper;
import org.springframework.stereotype.Repository;

@Repository
public class RoleRepository {
    private final SysRoleMapper roles;
    private final SysRoleMenuMapper roleMenus;
    private final SysRoleMenuActionMapper roleActions;
    private final SysUserRoleMapper userRoles;
    private final SysMenuMapper menus;
    private final SysMenuActionMapper menuActions;
    private final SysPermissionActionMapper actions;

    public RoleRepository(SysRoleMapper roles, SysRoleMenuMapper roleMenus, SysRoleMenuActionMapper roleActions,
            SysUserRoleMapper userRoles, SysMenuMapper menus, SysMenuActionMapper menuActions,
            SysPermissionActionMapper actions) {
        this.roles = roles;
        this.roleMenus = roleMenus;
        this.roleActions = roleActions;
        this.userRoles = userRoles;
        this.menus = menus;
        this.menuActions = menuActions;
        this.actions = actions;
    }

    public Page<SysRoleEntity> findPage(long page, int size, String userType, String code, String name, String status) {
        return roles.selectPageByCondition(new Page<>(page, size), userType, code, name, status);
    }

    public SysRoleEntity findById(int id) {
        return roles.selectById(id);
    }

    public long countByCode(String userType, String code, Integer excludedId) {
        return roles.countByCode(userType, code, excludedId);
    }

    public int insert(SysRoleEntity role) {
        return roles.insert(role);
    }

    public int update(SysRoleEntity role) {
        return roles.updateDetails(role);
    }

    public int updateStatus(int id, String status, int actorId) {
        return roles.updateStatus(id, status, actorId);
    }

    public int touch(int id, int actorId) {
        return roles.touch(id, actorId);
    }

    public List<SysMenuEntity> findMenus(String userType) {
        return menus.selectActiveByUserType(userType);
    }

    public List<MenuActionRecord> findMenuActions() {
        return menuActions.selectAllActive();
    }

    public List<SysPermissionActionEntity> findActions() {
        return actions.selectList(null);
    }

    public List<RoleMenuRecord> findRoleMenus(int roleId) {
        return roleMenus.selectByRoleId(roleId);
    }

    public List<RoleMenuActionRecord> findRoleActions(List<Integer> roleMenuIds) {
        return roleMenuIds.isEmpty() ? List.of() : roleActions.selectByRoleMenuIds(roleMenuIds);
    }

    public void replaceAuthorization(int roleId, Map<Integer, List<Integer>> grants, int actorId) {
        roleActions.softDeleteByRoleId(roleId, actorId);
        roleMenus.softDeleteByRoleId(roleId, actorId);
        grants.keySet().forEach(menuId -> roleMenus.insertMenu(roleId, menuId, actorId));
        Map<Integer, Integer> relationIds = new LinkedHashMap<>();
        roleMenus.selectByRoleId(roleId).forEach(row -> relationIds.put(row.menuId(), row.id()));
        grants.forEach((menuId, actionIds) -> actionIds.forEach(actionId ->
                roleActions.insertAction(relationIds.get(menuId), actionId, actorId)));
    }

    public void delete(int roleId, int actorId) {
        roleActions.softDeleteByRoleId(roleId, actorId);
        roleMenus.softDeleteByRoleId(roleId, actorId);
        userRoles.softDeleteByRoleId(roleId, actorId);
        roles.softDelete(roleId, actorId);
    }
}
