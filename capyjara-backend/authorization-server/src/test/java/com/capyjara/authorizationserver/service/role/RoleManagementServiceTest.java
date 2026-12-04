package com.capyjara.authorizationserver.service.role;

import java.util.List;
import java.util.Map;
import java.util.Set;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.capyjara.authorizationserver.dto.role.RoleRequests.*;
import com.capyjara.authorizationserver.entity.role.SysRoleEntity;
import com.capyjara.authorizationserver.entity.role.RoleMenuRecord;
import com.capyjara.authorizationserver.entity.role.RoleMenuActionRecord;
import com.capyjara.authorizationserver.entity.menu.SysMenuEntity;
import com.capyjara.authorizationserver.entity.menu.MenuActionRecord;
import com.capyjara.authorizationserver.entity.permission.SysPermissionActionEntity;
import com.capyjara.authorizationserver.exception.role.*;
import com.capyjara.authorizationserver.repository.role.RoleRepository;
import com.capyjara.common.security.LoginUser;
import org.junit.jupiter.api.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class RoleManagementServiceTest {
    private final RoleRepository repository = mock(RoleRepository.class);
    private final RoleManagementService service = new RoleManagementService(repository);

    @BeforeEach void setup() {
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                new LoginUser(9,"WEB","tester",null,null,Set.of(),Set.of()),null,List.of()));
        when(repository.findById(1)).thenReturn(role());
        when(repository.touch(1,9)).thenReturn(1);
    }
    @AfterEach void clear() { SecurityContextHolder.clearContext(); }

    @Test void paginationMapsCountsAndFilters() {
        var query = new RoleQuery();query.setRoleName(" 运营 ");
        var page = new Page<SysRoleEntity>(1,20,1);page.setRecords(List.of(role()));
        when(repository.findPage(1,20,"WEB",null,"运营",null)).thenReturn(page);
        assertThat(service.list(query).records()).hasSize(1);
    }

    @Test void creationSetsDefaultsAndAudits() {
        service.create(new CreateRoleRequest("CLIENT","reader","阅读者",null));
        var captor = org.mockito.ArgumentCaptor.forClass(SysRoleEntity.class);
        verify(repository).insert(captor.capture());
        assertThat(captor.getValue().getUserType()).isEqualTo("CLIENT");
        assertThat(captor.getValue().getRoleStatus()).isEqualTo("ENABLED");
        assertThat(captor.getValue().getDeleteFlag()).isEqualTo("NO");
        assertThat(captor.getValue().getCreateBy()).isEqualTo(9);
    }

    @Test void editingCodeChecksUniquenessAndPreservesGroup() {
        when(repository.update(any())).thenReturn(1);
        assertThat(service.update(1,new UpdateRoleRequest("new_code","编辑者",null,null)).roleCode()).isEqualTo("new_code");
        verify(repository).countByCode("WEB","new_code",1);
        when(repository.countByCode("WEB","duplicate",1)).thenReturn(1L);
        assertError(() -> service.update(1,new UpdateRoleRequest("duplicate","重复",null,null)), RoleApiErrorCodeEnum.ROLE_CODE_EXISTS);
    }

    @Test void mapsConcurrentUniqueConstraintAndMissingRole() {
        when(repository.insert(any())).thenThrow(new org.springframework.dao.DuplicateKeyException("duplicate"));
        assertError(() -> service.create(new CreateRoleRequest("WEB","reader","读者",null)),RoleApiErrorCodeEnum.ROLE_CODE_EXISTS);
        assertError(() -> service.get(404),RoleApiErrorCodeEnum.ROLE_NOT_FOUND);
    }

    @Test void disablePreservesAssociationsAndDeleteClearsThem() {
        when(repository.updateStatus(1,"DISABLED",9)).thenReturn(1);
        service.setStatus(1,"DISABLED");
        verify(repository,never()).replaceAuthorization(anyInt(),anyMap(),anyInt());
        verify(repository,never()).delete(anyInt(),anyInt());
        service.delete(1);
        verify(repository).delete(1,9);
    }

    @Test void replacementIncludesAncestorsAndAllowsVisibilityWithoutActions() {
        fixtures();
        service.replaceAuthorization(1,List.of(new PageGrant(2,List.of(11))));
        verify(repository).replaceAuthorization(1,Map.of(1,List.of(),2,List.of(11)),9);
        service.replaceAuthorization(1,List.of(new PageGrant(2,List.of())));
        verify(repository).replaceAuthorization(1,Map.of(1,List.of(),2,List.of()),9);
        service.replaceAuthorization(1,List.of());
        verify(repository).replaceAuthorization(1,Map.of(),9);
    }

    @Test void rejectsWrongGroupDisabledAndDirectoryGrants() {
        fixtures();
        assertError(() -> service.replaceAuthorization(1,List.of(new PageGrant(99,List.of()))),RoleApiErrorCodeEnum.INVALID_MENU_GRANT);
        assertError(() -> service.replaceAuthorization(1,List.of(new PageGrant(1,List.of()))),RoleApiErrorCodeEnum.INVALID_MENU_GRANT);
        var page = menu(2,1,"PAGE");page.setMenuStatus("DISABLED");
        when(repository.findMenus("WEB")).thenReturn(List.of(menu(1,null,"DIRECTORY"),page));
        assertError(() -> service.replaceAuthorization(1,List.of(new PageGrant(2,List.of()))),RoleApiErrorCodeEnum.INVALID_MENU_GRANT);
    }

    @Test void rejectsDisabledAncestorsCyclesAndForeignActions() {
        fixtures();
        assertError(() -> service.replaceAuthorization(1,List.of(new PageGrant(2,List.of(12)))),RoleApiErrorCodeEnum.INVALID_ACTION_GRANT);
        var root = menu(1,null,"DIRECTORY");root.setMenuStatus("DISABLED");
        when(repository.findMenus("WEB")).thenReturn(List.of(root,menu(2,1,"PAGE")));
        assertError(() -> service.replaceAuthorization(1,List.of(new PageGrant(2,List.of()))),RoleApiErrorCodeEnum.INVALID_MENU_HIERARCHY);
        root.setMenuStatus("ENABLED");root.setParentId(1);
        assertError(() -> service.replaceAuthorization(1,List.of(new PageGrant(2,List.of()))),RoleApiErrorCodeEnum.INVALID_MENU_HIERARCHY);
    }

    @Test void rejectsDuplicateSelectionsBeforeWritingRelations() {
        fixtures();
        assertError(() -> service.replaceAuthorization(1,List.of(new PageGrant(2,List.of()),new PageGrant(2,List.of()))),RoleApiErrorCodeEnum.DUPLICATE_GRANT);
        assertError(() -> service.replaceAuthorization(1,List.of(new PageGrant(2,List.of(11,11)))),RoleApiErrorCodeEnum.DUPLICATE_GRANT);
        verify(repository,never()).replaceAuthorization(anyInt(),anyMap(),anyInt());
    }

    @Test void optionsAndAuthorizationReturnPageSelections() {
        fixtures();
        assertThat(service.options(1)).hasSize(2);
        when(repository.findRoleMenus(1)).thenReturn(List.of(new RoleMenuRecord(100,1),new RoleMenuRecord(101,2)));
        when(repository.findRoleActions(List.of(100,101))).thenReturn(List.of(new RoleMenuActionRecord(101,11)));
        assertThat(service.authorization(1).grants()).containsExactly(new PageGrant(2,List.of(11)));
    }

    private void fixtures() {
        when(repository.findMenus("WEB")).thenReturn(List.of(menu(1,null,"DIRECTORY"),menu(2,1,"PAGE")));
        when(repository.findMenuActions()).thenReturn(List.of(new MenuActionRecord(11,2,5)));
        var action = new SysPermissionActionEntity();action.setId(5);action.setActionCode("query");action.setActionName("查询");
        when(repository.findActions()).thenReturn(List.of(action));
    }
    private SysRoleEntity role() {
        var role = new SysRoleEntity();role.setId(1);role.setUserType("WEB");role.setRoleCode("reader");role.setRoleStatus("ENABLED");return role;
    }
    private SysMenuEntity menu(int id,Integer parent,String type) {
        var menu = new SysMenuEntity();menu.setId(id);menu.setParentId(parent);menu.setMenuType(type);menu.setUserType("WEB");
        menu.setMenuStatus("ENABLED");menu.setMenuName("测试");menu.setPermissionPrefix("sys:test");return menu;
    }
    private void assertError(Runnable call,RoleApiErrorCodeEnum code) {
        assertThatThrownBy(call::run).isInstanceOfSatisfying(RoleApiException.class,exception -> assertThat(exception.getErrorCode()).isEqualTo(code));
    }
}
