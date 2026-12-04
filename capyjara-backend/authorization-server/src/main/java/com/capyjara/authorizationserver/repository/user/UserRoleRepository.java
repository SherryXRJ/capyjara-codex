package com.capyjara.authorizationserver.repository.user;

import java.util.List;

import com.capyjara.authorizationserver.entity.role.SysRoleEntity;
import com.capyjara.authorizationserver.mapper.user.SysWebUserMapper;
import com.capyjara.authorizationserver.mapper.role.SysRoleMapper;
import com.capyjara.authorizationserver.mapper.role.SysUserRoleMapper;
import com.capyjara.common.core.enums.UserTypeEnum;
import org.springframework.stereotype.Repository;

@Repository
public class UserRoleRepository {
    private final SysWebUserMapper users;
    private final SysRoleMapper roles;
    private final SysUserRoleMapper userRoles;

    public UserRoleRepository(SysWebUserMapper users, SysRoleMapper roles, SysUserRoleMapper userRoles) {
        this.users = users;
        this.roles = roles;
        this.userRoles = userRoles;
    }

    public boolean existsWebUser(int id) {
        return users.existsActiveById(id);
    }

    public int touchWebUser(int id, int actorId) {
        return users.touchActiveById(id, actorId);
    }

    public List<Integer> findRoleIds(int userId) {
        return userRoles.selectRoleIds(UserTypeEnum.WEB.code(), userId);
    }

    public List<SysRoleEntity> findRoles(List<Integer> ids) {
        return ids.isEmpty() ? List.of() : roles.selectByIds(ids);
    }

    public void updateAssignments(int userId, List<Integer> removed, List<Integer> added, int actorId) {
        if (!removed.isEmpty()) userRoles.softDeleteSelected(UserTypeEnum.WEB.code(), userId, removed, actorId);
        added.forEach(roleId -> userRoles.insertRole(UserTypeEnum.WEB.code(), userId, roleId, actorId));
    }
}
