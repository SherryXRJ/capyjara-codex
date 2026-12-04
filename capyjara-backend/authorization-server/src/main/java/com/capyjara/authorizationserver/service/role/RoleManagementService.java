package com.capyjara.authorizationserver.service.role;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import com.capyjara.authorizationserver.dto.role.RoleRequests.CreateRoleRequest;
import com.capyjara.authorizationserver.dto.role.RoleRequests.UpdateRoleRequest;
import com.capyjara.authorizationserver.dto.role.RoleRequests.RoleQuery;
import com.capyjara.authorizationserver.dto.role.RoleRequests.PageGrant;
import com.capyjara.authorizationserver.dto.role.RoleResponses.RoleResponse;
import com.capyjara.authorizationserver.dto.role.RoleResponses.AuthorizationResponse;
import com.capyjara.authorizationserver.dto.role.RoleResponses.MenuOption;
import com.capyjara.authorizationserver.dto.role.RoleResponses.ActionOption;
import com.capyjara.authorizationserver.entity.role.SysRoleEntity;
import com.capyjara.authorizationserver.entity.menu.SysMenuEntity;
import com.capyjara.authorizationserver.entity.menu.MenuActionRecord;
import com.capyjara.authorizationserver.entity.menu.MenuTypeEnum;
import com.capyjara.authorizationserver.entity.permission.SysPermissionActionEntity;
import com.capyjara.authorizationserver.exception.role.RoleApiErrorCodeEnum;
import com.capyjara.authorizationserver.exception.role.RoleApiException;
import com.capyjara.authorizationserver.repository.role.RoleRepository;
import com.capyjara.common.core.enums.EnableStatusEnum;
import com.capyjara.common.core.enums.DeleteFlagEnum;
import com.capyjara.common.security.SecurityUtils;
import com.capyjara.common.web.api.page.PageResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class RoleManagementService {
    private static final Logger logger = LoggerFactory.getLogger(RoleManagementService.class);
    private final RoleRepository repository;

    public RoleManagementService(RoleRepository repository) {
         this.repository = repository;
     }

    public PageResult<RoleResponse> list(RoleQuery query) {
        SecurityUtils.requireWebLoginUser();
        var page = repository.findPage(query.getPage(), query.getSize(), query.getUserType(),
                optional(query.getRoleCode()), optional(query.getRoleName()), query.getRoleStatus());
        logger.debug("Roles queried: userType={}, page={}, total={}", query.getUserType(), page.getCurrent(), page.getTotal());
        return PageResult.of(page.getCurrent(), Math.toIntExact(page.getSize()), page.getTotal(),
                page.getRecords().stream().map(RoleResponse::from).toList());
    }

    public RoleResponse get(int id) {
        SecurityUtils.requireWebLoginUser();
        return RoleResponse.from(requireRole(id));
    }

    @Transactional
    public RoleResponse create(CreateRoleRequest request) {
        int actorId = SecurityUtils.requireWebLoginUser().userId();
        ensureUnique(request.userType(), request.roleCode(), null);
        var role = new SysRoleEntity();
        role.setUserType(request.userType());
        role.setRoleCode(request.roleCode());
        role.setRoleName(request.roleName().trim());
        role.setDescription(optional(request.description()));
        role.setRoleStatus(EnableStatusEnum.ENABLED.code());
        role.setCreateBy(actorId);
        role.setUpdateBy(actorId);
        role.setCreateAt(LocalDateTime.now());
        role.setUpdateAt(role.getCreateAt());
        role.setDeleteFlag(DeleteFlagEnum.NOT_DELETED.code());
        uniqueWrite(() -> repository.insert(role));
        logger.info("Role create executed: actorId={}, roleId={}", actorId, role.getId());
        return RoleResponse.from(role);
    }

    @Transactional
    public RoleResponse update(int id, UpdateRoleRequest request) {
        int actorId = SecurityUtils.requireWebLoginUser().userId();
        var role = requireRole(id);
        ensureUnique(role.getUserType(), request.roleCode(), id);
        role.setRoleCode(request.roleCode());
        role.setRoleName(request.roleName().trim());
        role.setDescription(optional(request.description()));
        role.setUpdateBy(actorId);
        uniqueWrite(() -> requireAffected(repository.update(role)));
        logger.info("Role update executed: actorId={}, roleId={}", actorId, id);
        return RoleResponse.from(role);
    }

    @Transactional
    public void setStatus(int id, String status) {
        int actorId = SecurityUtils.requireWebLoginUser().userId();
        requireRole(id);
        requireAffected(repository.updateStatus(id, status, actorId));
        logger.info("Role status update executed: actorId={}, roleId={}, status={}", actorId, id, status);
    }

    @Transactional
    public void delete(int id) {
        int actorId = SecurityUtils.requireWebLoginUser().userId();
        requireRole(id);
        requireAffected(repository.touch(id, actorId));
        repository.delete(id, actorId);
        logger.info("Role delete executed: actorId={}, roleId={}", actorId, id);
    }

    public List<MenuOption> options(int roleId) {
        SecurityUtils.requireWebLoginUser();
        var role = requireRole(roleId);
        Map<Integer, SysMenuEntity> menus = indexMenus(role.getUserType());
        Map<Integer, SysPermissionActionEntity> actions = indexActions();
        List<MenuActionRecord> relations = repository.findMenuActions();
        List<MenuOption> result = new ArrayList<>();
        for (var menu : menus.values()) {
            if (!hierarchyEnabled(menu, menus)) continue;
            List<ActionOption> choices = relations.stream()
                    .filter(row -> Objects.equals(row.menuId(), menu.getId()) && actions.containsKey(row.actionId()))
                    .map(row -> new ActionOption(row.id(), row.actionId(), actions.get(row.actionId()).getActionCode(),
                            actions.get(row.actionId()).getActionName())).toList();
            result.add(new MenuOption(menu.getId(), menu.getParentId(), menu.getMenuName(), menu.getMenuType(), choices));
        }
        return result;
    }

    public AuthorizationResponse authorization(int roleId) {
        SecurityUtils.requireWebLoginUser();
        var role = requireRole(roleId);
        var menus = indexMenus(role.getUserType());
        var relations = repository.findRoleMenus(roleId);
        Map<Integer, List<Integer>> actions = new HashMap<>();
        repository.findRoleActions(relations.stream().map(row -> row.id()).toList()).forEach(row ->
                actions.computeIfAbsent(row.roleMenuId(), key -> new ArrayList<>()).add(row.menuActionId()));
        return new AuthorizationResponse(relations.stream()
                .filter(row -> menus.containsKey(row.menuId()) && MenuTypeEnum.PAGE.code().equals(menus.get(row.menuId()).getMenuType()))
                .map(row -> new PageGrant(row.menuId(), List.copyOf(actions.getOrDefault(row.id(), List.of())))).toList());
    }

    @Transactional
    public void replaceAuthorization(int roleId, List<PageGrant> pages) {
        int actorId = SecurityUtils.requireWebLoginUser().userId();
        var role = requireRole(roleId);
        // The ordinary UPDATE serializes replacements for this role. No SELECT locking or version check.
        requireAffected(repository.touch(roleId, actorId));
        var menus = indexMenus(role.getUserType());
        Map<Integer, MenuActionRecord> menuActions = new HashMap<>();
        repository.findMenuActions().forEach(row -> menuActions.put(row.id(), row));
        var actions = indexActions();
        Map<Integer, List<Integer>> grants = new LinkedHashMap<>();
        Set<Integer> selectedPages = new HashSet<>();
        for (PageGrant page : pages) {
            if (!selectedPages.add(page.menuId()) || new HashSet<>(page.menuActionIds()).size() != page.menuActionIds().size()) {
                throw new RoleApiException(RoleApiErrorCodeEnum.DUPLICATE_GRANT);
            }
            var menu = menus.get(page.menuId());
            if (menu == null || !MenuTypeEnum.PAGE.code().equals(menu.getMenuType())
                    || !EnableStatusEnum.ENABLED.code().equals(menu.getMenuStatus())) {
                throw new RoleApiException(RoleApiErrorCodeEnum.INVALID_MENU_GRANT);
            }
            if (!hierarchyEnabled(menu, menus)) throw new RoleApiException(RoleApiErrorCodeEnum.INVALID_MENU_HIERARCHY);
            for (Integer actionId : page.menuActionIds()) {
                var relation = menuActions.get(actionId);
                if (relation == null || !Objects.equals(relation.menuId(), menu.getId())
                        || !actions.containsKey(relation.actionId()) || !StringUtils.hasText(menu.getPermissionPrefix())) {
                    throw new RoleApiException(RoleApiErrorCodeEnum.INVALID_ACTION_GRANT);
                }
            }
            grants.put(menu.getId(), List.copyOf(page.menuActionIds()));
            Integer parentId = menu.getParentId();
            while (parentId != null) {
                grants.putIfAbsent(parentId, List.of());
                parentId = menus.get(parentId).getParentId();
            }
        }
        repository.replaceAuthorization(roleId, grants, actorId);
        logger.info("Role authorization replacement executed: actorId={}, roleId={}, pages={}", actorId, roleId, pages.size());
    }

    private Map<Integer, SysMenuEntity> indexMenus(String userType) {
        Map<Integer, SysMenuEntity> menus = new LinkedHashMap<>();
        repository.findMenus(userType).forEach(menu -> menus.put(menu.getId(), menu));
        return menus;
    }

    private Map<Integer, SysPermissionActionEntity> indexActions() {
        Map<Integer, SysPermissionActionEntity> actions = new HashMap<>();
        repository.findActions().forEach(action -> actions.put(action.getId(), action));
        return actions;
    }

    private boolean hierarchyEnabled(SysMenuEntity menu, Map<Integer, SysMenuEntity> menus) {
        Set<Integer> visited = new HashSet<>();
        SysMenuEntity current = menu;
        while (current != null) {
            if (!visited.add(current.getId()) || !EnableStatusEnum.ENABLED.code().equals(current.getMenuStatus())) return false;
            if (current.getParentId() == null) return true;
            current = menus.get(current.getParentId());
            if (current == null || !MenuTypeEnum.DIRECTORY.code().equals(current.getMenuType())) return false;
        }
        return false;
    }

    private SysRoleEntity requireRole(int id) {
        var role = repository.findById(id);
        if (role == null) throw new RoleApiException(RoleApiErrorCodeEnum.ROLE_NOT_FOUND);
        return role;
    }

    private void requireAffected(int count) {
        if (count == 0) throw new RoleApiException(RoleApiErrorCodeEnum.ROLE_NOT_FOUND);
    }

    private void ensureUnique(String userType, String code, Integer excludedId) {
        if (repository.countByCode(userType, code, excludedId) > 0) throw new RoleApiException(RoleApiErrorCodeEnum.ROLE_CODE_EXISTS);
    }

    private void uniqueWrite(Runnable action) {
        try { action.run(); }
        catch (DuplicateKeyException exception) { throw new RoleApiException(RoleApiErrorCodeEnum.ROLE_CODE_EXISTS); }
    }

    private String optional(String value) {
         return StringUtils.hasText(value) ? value.trim() : null;
     }
}
