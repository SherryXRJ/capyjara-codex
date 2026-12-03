package com.capyjara.authorizationserver.service.menu;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

import com.capyjara.authorizationserver.dto.menu.MenuRequests.CreateMenuRequest;
import com.capyjara.authorizationserver.dto.menu.MenuRequests.MenuQuery;
import com.capyjara.authorizationserver.dto.menu.MenuRequests.UpdateMenuRequest;
import com.capyjara.authorizationserver.dto.menu.MenuResponse;
import com.capyjara.authorizationserver.entity.menu.MenuTypeEnum;
import com.capyjara.authorizationserver.entity.menu.SysMenuEntity;
import com.capyjara.authorizationserver.exception.menu.MenuApiErrorCodeEnum;
import com.capyjara.authorizationserver.exception.menu.MenuApiException;
import com.capyjara.authorizationserver.repository.menu.MenuRepository;
import com.capyjara.common.core.enums.DeleteFlagEnum;
import com.capyjara.common.core.enums.EnableStatusEnum;
import com.capyjara.common.security.SecurityUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class MenuManagementService {
    private static final Logger logger = LoggerFactory.getLogger(MenuManagementService.class);
    private static final Pattern PREFIX_PATTERN = Pattern.compile("[a-z][a-z0-9_]*(?::[a-z][a-z0-9_]*)+");
    private final MenuRepository repository;

    public MenuManagementService(MenuRepository repository) {
        this.repository = repository;
    }

    public List<MenuResponse> tree(MenuQuery query) {
        SecurityUtils.requireWebLoginUser();
        List<SysMenuEntity> menus = repository.findAll(query.getUserType());
        Map<Integer, SysMenuEntity> byId = index(menus);
        Set<Integer> included = new HashSet<>();
        String name = optional(query.getMenuName());
        for (SysMenuEntity menu : menus) {
            if ((name == null || menu.getMenuName().contains(name))
                    && (query.getMenuStatus() == null || query.getMenuStatus().equals(menu.getMenuStatus()))) {
                Integer id = menu.getId();
                Set<Integer> path = new HashSet<>();
                while (id != null && byId.containsKey(id)) {
                    if (!path.add(id)) throw new IllegalStateException("Menu hierarchy contains a cycle");
                    included.add(id);
                    id = byId.get(id).getParentId();
                }
            }
        }
        Map<Integer, List<SysMenuEntity>> children = new HashMap<>();
        List<SysMenuEntity> roots = new ArrayList<>();
        for (SysMenuEntity menu : menus) {
            if (!included.contains(menu.getId())) continue;
            if (menu.getParentId() == null) roots.add(menu);
            else if (!byId.containsKey(menu.getParentId())) throw new IllegalStateException("Menu parent is missing");
            else children.computeIfAbsent(menu.getParentId(), key -> new ArrayList<>()).add(menu);
        }
        logger.debug("Menu tree queried: userType={}, matchedWithAncestors={}", query.getUserType(), included.size());
        return roots.stream().map(menu -> toTree(menu, children)).toList();
    }

    public MenuResponse get(int id) {
        SecurityUtils.requireWebLoginUser();
        return MenuResponse.from(requireMenu(id), List.of());
    }

    @Transactional
    public MenuResponse create(CreateMenuRequest request) {
        int actorId = SecurityUtils.requireWebLoginUser().userId();
        List<SysMenuEntity> menus = repository.findAll(request.userType());
        validateParent(null, request.parentId(), index(menus));
        SysMenuEntity menu = new SysMenuEntity();
        menu.setUserType(request.userType());
        menu.setMenuType(request.menuType());
        menu.setParentId(request.parentId());
        menu.setMenuCode(request.menuCode().trim());
        menu.setMenuName(request.menuName().trim());
        menu.setRouteUrl(optional(request.routeUrl()));
        menu.setPermissionPrefix(optional(request.permissionPrefix()));
        menu.setIcon(optional(request.icon()));
        menu.setSortOrder(request.sortOrder());
        menu.setMenuStatus(EnableStatusEnum.ENABLED.code());
        validateFields(menu);
        menu.setCreateBy(actorId);
        menu.setUpdateBy(actorId);
        menu.setCreateAt(LocalDateTime.now());
        menu.setUpdateAt(menu.getCreateAt());
        menu.setDeleteFlag(DeleteFlagEnum.NOT_DELETED.code());
        uniqueWrite(() -> repository.insert(menu));
        logger.info("Menu create executed: actorId={}, menuId={}", actorId, menu.getId());
        return MenuResponse.from(menu, List.of());
    }

    @Transactional
    public MenuResponse update(int id, UpdateMenuRequest request) {
        int actorId = SecurityUtils.requireWebLoginUser().userId();
        SysMenuEntity menu = requireMenu(id);
        validateParent(id, request.parentId(), index(repository.findAll(menu.getUserType())));
        menu.setParentId(request.parentId());
        menu.setMenuCode(request.menuCode().trim());
        menu.setMenuName(request.menuName().trim());
        menu.setRouteUrl(optional(request.routeUrl()));
        menu.setPermissionPrefix(optional(request.permissionPrefix()));
        menu.setIcon(optional(request.icon()));
        menu.setSortOrder(request.sortOrder());
        menu.setUpdateBy(actorId);
        validateFields(menu);
        if (menu.getPermissionPrefix() == null && !repository.findActionIds(id).isEmpty()) {
            throw new MenuApiException(MenuApiErrorCodeEnum.MENU_HAS_ACTIONS);
        }
        uniqueWrite(() -> repository.update(menu));
        logger.info("Menu update executed: actorId={}, menuId={}", actorId, id);
        return MenuResponse.from(menu, List.of());
    }

    @Transactional
    public void setStatus(int id, String status) {
        int actorId = SecurityUtils.requireWebLoginUser().userId();
        requireMenu(id);
        repository.updateStatus(id, status, actorId);
        logger.info("Menu status update executed: actorId={}, menuId={}, status={}", actorId, id, status);
    }

    @Transactional
    public void delete(int id) {
        int actorId = SecurityUtils.requireWebLoginUser().userId();
        SysMenuEntity menu = requireMenu(id);
        if (repository.findAll(menu.getUserType()).stream().anyMatch(child -> Objects.equals(child.getParentId(), id))) {
            throw new MenuApiException(MenuApiErrorCodeEnum.MENU_HAS_CHILDREN);
        }
        if (repository.hasRoleGrant(id)) throw new MenuApiException(MenuApiErrorCodeEnum.MENU_GRANTED_TO_ROLE);
        repository.replaceActions(id, List.of(), actorId);
        repository.softDelete(id, actorId);
        logger.info("Menu delete executed: actorId={}, menuId={}", actorId, id);
    }

    public List<Integer> getActions(int id) {
        SecurityUtils.requireWebLoginUser();
        requireMenu(id);
        return repository.findActionIds(id);
    }

    @Transactional
    public void replaceActions(int id, List<Integer> actionIds) {
        int actorId = SecurityUtils.requireWebLoginUser().userId();
        SysMenuEntity menu = requireMenu(id);
        if (!MenuTypeEnum.PAGE.code().equals(menu.getMenuType()) || (!actionIds.isEmpty() && menu.getPermissionPrefix() == null)) {
            throw new MenuApiException(MenuApiErrorCodeEnum.INVALID_MENU_FIELDS);
        }
        if (new HashSet<>(actionIds).size() != actionIds.size()) {
            throw new MenuApiException(MenuApiErrorCodeEnum.INVALID_ACTION_SELECTION);
        }
        for (int actionId : actionIds.stream().sorted().toList()) {
            if (repository.findAction(actionId) == null) throw new MenuApiException(MenuApiErrorCodeEnum.INVALID_ACTION_SELECTION);
        }
        repository.replaceActions(id, actionIds, actorId);
        logger.info("Menu action replacement executed: actorId={}, menuId={}", actorId, id);
    }

    private SysMenuEntity requireMenu(int id) {
        SysMenuEntity menu = repository.findById(id);
        if (menu == null) throw new MenuApiException(MenuApiErrorCodeEnum.MENU_NOT_FOUND);
        return menu;
    }

    private Map<Integer, SysMenuEntity> index(List<SysMenuEntity> menus) {
        Map<Integer, SysMenuEntity> result = new HashMap<>();
        menus.forEach(menu -> result.put(menu.getId(), menu));
        return result;
    }

    private void validateParent(Integer id, Integer parentId, Map<Integer, SysMenuEntity> menus) {
        Set<Integer> visited = new HashSet<>();
        Integer current = parentId;
        while (current != null) {
            SysMenuEntity parent = menus.get(current);
            if (Objects.equals(current, id) || !visited.add(current) || parent == null
                    || !MenuTypeEnum.DIRECTORY.code().equals(parent.getMenuType())) {
                throw new MenuApiException(MenuApiErrorCodeEnum.INVALID_PARENT);
            }
            current = parent.getParentId();
        }
    }

    private void validateFields(SysMenuEntity menu) {
        if (MenuTypeEnum.DIRECTORY.code().equals(menu.getMenuType()) && menu.getPermissionPrefix() != null) {
            throw new MenuApiException(MenuApiErrorCodeEnum.INVALID_MENU_FIELDS);
        }
        if (menu.getPermissionPrefix() != null && !PREFIX_PATTERN.matcher(menu.getPermissionPrefix()).matches()) {
            throw new MenuApiException(MenuApiErrorCodeEnum.INVALID_MENU_FIELDS);
        }
    }

    private MenuResponse toTree(SysMenuEntity menu, Map<Integer, List<SysMenuEntity>> children) {
        return MenuResponse.from(menu, children.getOrDefault(menu.getId(), List.of()).stream()
                .map(child -> toTree(child, children)).toList());
    }

    private void uniqueWrite(Runnable write) {
        try { write.run(); }
        catch (DuplicateKeyException exception) { throw new MenuApiException(MenuApiErrorCodeEnum.MENU_CODE_OR_PREFIX_EXISTS); }
    }

    private String optional(String text) {
         return StringUtils.hasText(text) ? text.trim() : null;
     }

}
