package com.capyjara.authorizationserver.service.menu;

import java.util.*;
import com.capyjara.authorizationserver.dto.menu.MenuRequests.*;
import com.capyjara.authorizationserver.entity.menu.SysMenuEntity;
import com.capyjara.authorizationserver.entity.permission.SysPermissionActionEntity;
import com.capyjara.authorizationserver.exception.menu.*;
import com.capyjara.authorizationserver.repository.menu.MenuRepository;
import com.capyjara.common.security.LoginUser;
import org.junit.jupiter.api.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class MenuManagementServiceTest {
    private final MenuRepository repository = mock(MenuRepository.class);
    private final MenuManagementService service = new MenuManagementService(repository);

    @BeforeEach
    void login() {
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                new LoginUser(9, "WEB", "tester", "测试", null, Set.of(), Set.of()), null, List.of()));
    }

    @AfterEach
    void clear() { SecurityContextHolder.clearContext(); }

    @Test
    void filteredTreeIncludesAncestorsButNotUnmatchedSiblings() {
        var root = menu(1, null, "DIRECTORY", "系统");
        var page = menu(2, 1, "PAGE", "用户");
        when(repository.findAll("WEB")).thenReturn(List.of(root, page, menu(3, 1, "PAGE", "字典")));
        var query = new MenuQuery(); query.setMenuName("用户");
        var result = service.tree(query);
        assertThat(result).hasSize(1);
        assertThat(result.getFirst().children()).extracting(x -> x.menuName()).containsExactly("用户");
        verify(repository).findAll("WEB");
    }

    @Test
    void createsWithAuditDefaultStatusAndNullRoot() {
        when(repository.findAll("WEB")).thenReturn(List.of());
        when(repository.insert(any())).thenAnswer(invocation -> {
            invocation.<SysMenuEntity>getArgument(0).setId(10);
            return 1;
        });
        service.create(new CreateMenuRequest("WEB", null, "system", "系统", "DIRECTORY", null, null, null, 1));
        var captor = org.mockito.ArgumentCaptor.forClass(SysMenuEntity.class);
        verify(repository).insert(captor.capture());
        assertThat(captor.getValue().getMenuStatus()).isEqualTo("ENABLED");
        assertThat(captor.getValue().getCreateBy()).isEqualTo(9);
        assertThat(captor.getValue().getParentId()).isNull();
    }

    @Test
    void rejectsCrossGroupOrPageParent() {
        when(repository.findAll("WEB")).thenReturn(List.of(menu(2, null, "PAGE", "页面")));
        assertError(() -> service.create(new CreateMenuRequest("WEB", 99, "a", "A", "PAGE", null, null, null, 1)), MenuApiErrorCodeEnum.INVALID_PARENT);
        assertError(() -> service.create(new CreateMenuRequest("WEB", 2, "a", "A", "PAGE", null, null, null, 1)), MenuApiErrorCodeEnum.INVALID_PARENT);
        verify(repository, never()).insert(any());
    }

    @Test
    void preventsMovingDirectoryUnderItsDescendant() {
        var root = menu(1, null, "DIRECTORY", "系统");
        when(repository.findById(1)).thenReturn(root);
        when(repository.findAll("WEB")).thenReturn(List.of(root, menu(2, 1, "DIRECTORY", "下级")));
        assertError(() -> service.update(1, update(2, "system", null)), MenuApiErrorCodeEnum.INVALID_PARENT);
        verify(repository, never()).update(any());
    }

    @Test
    void editsCodeAndPrefixButPreservesTypeAndUserGroup() {
        var page = menu(2, null, "PAGE", "页面");
        when(repository.findById(2)).thenReturn(page);
        when(repository.findAll("WEB")).thenReturn(List.of(page));
        var result = service.update(2, update(null, "new_code", "sys:new"));
        assertThat(result.menuCode()).isEqualTo("new_code");
        assertThat(result.permissionPrefix()).isEqualTo("sys:new");
        assertThat(result.userType()).isEqualTo("WEB");
        assertThat(result.menuType()).isEqualTo("PAGE");
        verify(repository).update(page);
    }

    @Test
    void refusesClearingPrefixWithActions() {
        var page = menu(2, null, "PAGE", "页面");
        when(repository.findById(2)).thenReturn(page);
        when(repository.findAll("WEB")).thenReturn(List.of(page));
        when(repository.findActionIds(2)).thenReturn(List.of(1));
        assertError(() -> service.update(2, update(null, "page", null)), MenuApiErrorCodeEnum.MENU_HAS_ACTIONS);
    }

    @Test
    void deletesLeafAndAssociationsButRefusesChildrenOrRoleGrants() {
        var root = menu(1, null, "DIRECTORY", "系统");
        when(repository.findById(1)).thenReturn(root);
        when(repository.findAll("WEB")).thenReturn(List.of(root, menu(2, 1, "PAGE", "页面")));
        assertError(() -> service.delete(1), MenuApiErrorCodeEnum.MENU_HAS_CHILDREN);
        when(repository.findAll("WEB")).thenReturn(List.of(root));
        when(repository.hasRoleGrant(1)).thenReturn(true);
        assertError(() -> service.delete(1), MenuApiErrorCodeEnum.MENU_GRANTED_TO_ROLE);
        when(repository.hasRoleGrant(1)).thenReturn(false);
        service.delete(1);
        var order = inOrder(repository);
        order.verify(repository).replaceActions(1, List.of(), 9);
        order.verify(repository).softDelete(1, 9);
    }

    @Test
    void replacesEntireActionSelectionAndSupportsClearing() {
        var page = menu(2, null, "PAGE", "页面");
        when(repository.findById(2)).thenReturn(page);
        when(repository.findAll("WEB")).thenReturn(List.of(page));
        when(repository.findAction(1)).thenReturn(new SysPermissionActionEntity());
        service.replaceActions(2, List.of(1));
        verify(repository).replaceActions(2, List.of(1), 9);
        service.replaceActions(2, List.of());
        verify(repository).replaceActions(2, List.of(), 9);
        assertError(() -> service.replaceActions(2, List.of(1, 1)), MenuApiErrorCodeEnum.INVALID_ACTION_SELECTION);
        assertError(() -> service.replaceActions(2, List.of(99)), MenuApiErrorCodeEnum.INVALID_ACTION_SELECTION);
    }

    @Test
    void mapsDatabaseUniquenessConflictToBusinessCode() {
        when(repository.findAll("WEB")).thenReturn(List.of());
        when(repository.insert(any())).thenThrow(new org.springframework.dao.DuplicateKeyException("duplicate"));
        assertError(() -> service.create(new CreateMenuRequest("WEB", null, "system", "系统", "DIRECTORY", null, null, null, 1)),
                MenuApiErrorCodeEnum.MENU_CODE_OR_PREFIX_EXISTS);
    }

    @Test
    void missingMenuHasBusinessErrorAndStatusChangeOnlyUpdatesStatus() {
        assertError(() -> service.get(404), MenuApiErrorCodeEnum.MENU_NOT_FOUND);
        var page = menu(2, null, "PAGE", "页面");
        when(repository.findById(2)).thenReturn(page);
        when(repository.findAll("WEB")).thenReturn(List.of(page));
        service.setStatus(2, "DISABLED");
        verify(repository).updateStatus(2, "DISABLED", 9);
        verify(repository, never()).replaceActions(anyInt(), anyList(), anyInt());
    }

    private UpdateMenuRequest update(Integer parentId, String code, String prefix) {
        return new UpdateMenuRequest(parentId, code, "名称", "/page", prefix, null, 1, null, null);
    }

    private SysMenuEntity menu(int id, Integer parentId, String type, String name) {
        var menu = new SysMenuEntity();menu.setId(id);menu.setParentId(parentId);menu.setUserType("WEB");
        menu.setMenuType(type);menu.setMenuName(name);menu.setMenuCode("menu_" + id);
        menu.setMenuStatus("ENABLED");menu.setSortOrder(1);
        if (type.equals("PAGE")) menu.setPermissionPrefix("sys:page" + id);
        return menu;
    }

    private void assertError(Runnable call, MenuApiErrorCodeEnum error) {
        assertThatThrownBy(call::run).isInstanceOfSatisfying(MenuApiException.class,
                exception -> assertThat(exception.getErrorCode()).isEqualTo(error));
    }
}
