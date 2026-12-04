package com.capyjara.authorizationserver.service.role;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import com.capyjara.authorizationserver.dto.role.RoleRequests.*;
import com.capyjara.authorizationserver.dto.menu.MenuRequests.*;
import com.capyjara.authorizationserver.exception.menu.MenuApiException;
import com.capyjara.authorizationserver.repository.role.RoleRepository;
import com.capyjara.authorizationserver.repository.menu.MenuRepository;
import com.capyjara.authorizationserver.service.menu.MenuManagementService;
import com.capyjara.authorizationserver.mapper.permission.SysPermissionActionMapper;
import com.capyjara.common.security.LoginUser;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import static org.assertj.core.api.Assertions.*;

@SpringBootTest(properties = "authorization-server.dictionary.warmup-enabled=false")
@EnabledIfSystemProperty(named = "runExternalRoleValidation", matches = "true")
@Transactional
class RoleExternalStorageTest {
    @Autowired RoleManagementService roles;
    @Autowired RoleRepository repository;
    @Autowired MenuManagementService menus;
    @Autowired MenuRepository menuRepository;
    @Autowired SysPermissionActionMapper actions;
    @Autowired org.springframework.transaction.PlatformTransactionManager transactionManager;
    @Autowired org.mybatis.spring.SqlSessionTemplate sqlSession;

    @AfterEach void clear() { SecurityContextHolder.clearContext(); }

    @Test void realMysqlCrudAuthorizationReplacementAndDeletionRollBack() {
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                new LoginUser(1,"WEB","validation",null,null,Set.of(),Set.of()),null,List.of()));
        String code = "validation_" + UUID.randomUUID().toString().replace("-", "");
        var role = roles.create(new CreateRoleRequest("WEB",code,"角色联调",null));
        var root = menus.create(new CreateMenuRequest("WEB",null,code,"目录","DIRECTORY",null,null,null,1));
        var page = menus.create(new CreateMenuRequest("WEB",root.id(),code+"_page","页面","PAGE","/test","validation:"+code,null,1));
        int actionId = actions.selectPageByCondition(new Page<>(1,100),null,null).getRecords().getFirst().getId();
        menus.replaceActions(page.id(),List.of(actionId));
        int menuActionId = roles.options(role.id()).stream().filter(option -> option.id().equals(page.id()))
                .findFirst().orElseThrow().actions().getFirst().menuActionId();
        var grant = new PageGrant(page.id(),List.of(menuActionId));
        roles.replaceAuthorization(role.id(),List.of(grant));
        assertThat(roles.authorization(role.id()).grants()).containsExactly(grant);
        assertThat(repository.findRoleMenus(role.id())).hasSize(2);
        var otherRole = roles.create(new CreateRoleRequest("WEB",code+"_other","其他角色",null));
        var otherPage = menus.create(new CreateMenuRequest("WEB",root.id(),code+"_other","其他页面","PAGE","/other","validation:"+code+"_other",null,2));
        menus.replaceActions(otherPage.id(),List.of(actionId));
        int otherRelationId = repository.findMenuActions().stream().filter(row -> row.menuId().equals(otherPage.id()))
                .findFirst().orElseThrow().id();
        var otherGrant = new PageGrant(otherPage.id(),List.of(otherRelationId));
        roles.replaceAuthorization(otherRole.id(),List.of(otherGrant));
        // Rollback restores both the cancelled menu relation and its role operation grant.
        var nested = new org.springframework.transaction.support.TransactionTemplate(transactionManager);
        nested.setPropagationBehavior(org.springframework.transaction.TransactionDefinition.PROPAGATION_NESTED);
        assertThatThrownBy(() -> nested.executeWithoutResult(status -> {
            menus.replaceActions(page.id(),List.of());
            throw new IllegalStateException("rollback validation");
        })).isInstanceOf(IllegalStateException.class).hasMessage("rollback validation");
        sqlSession.clearCache();
        assertThat(roles.authorization(role.id()).grants()).containsExactly(grant);
        assertThat(menuRepository.findActionIds(page.id())).containsExactly(actionId);
        assertThatThrownBy(() -> menus.delete(page.id())).isInstanceOf(MenuApiException.class);
        // Re-saving a selection keeps the permission ID and existing role grant.
        menus.replaceActions(page.id(),List.of(actionId));
        assertThat(repository.findMenuActions().stream().filter(row -> row.menuId().equals(page.id()))
                .findFirst().orElseThrow().id()).isEqualTo(menuActionId);
        assertThat(roles.authorization(role.id()).grants()).containsExactly(grant);
        int addedActionId = actions.selectPageByCondition(new Page<>(1,100),null,null).getRecords().stream()
                .filter(action -> action.getId() != actionId).findFirst().orElseThrow().getId();
        menus.replaceActions(page.id(),List.of(actionId,addedActionId));
        assertThat(roles.authorization(role.id()).grants()).containsExactly(grant);
        // Cancelling the old operation revokes its role grants but keeps menu visibility.
        menus.replaceActions(page.id(),List.of(addedActionId));
        assertThat(roles.authorization(otherRole.id()).grants()).containsExactly(otherGrant);
        assertThat(roles.authorization(role.id()).grants()).containsExactly(new PageGrant(page.id(),List.of()));
        assertThat(repository.findRoleMenus(role.id())).hasSize(2);
        menus.replaceActions(page.id(),List.of(actionId,addedActionId));
        int newMenuActionId = repository.findMenuActions().stream()
                .filter(row -> row.menuId().equals(page.id()) && row.actionId() == actionId)
                .findFirst().orElseThrow().id();
        assertThat(newMenuActionId).isNotEqualTo(menuActionId);
        assertThat(roles.authorization(role.id()).grants()).containsExactly(new PageGrant(page.id(),List.of()));
        grant = new PageGrant(page.id(),List.of(newMenuActionId));
        roles.replaceAuthorization(role.id(),List.of(grant));
        roles.setStatus(role.id(),"DISABLED");
        assertThat(roles.authorization(role.id()).grants()).containsExactly(grant);
        roles.setStatus(role.id(),"ENABLED");
        roles.update(role.id(),new UpdateRoleRequest(code+"_edit","修改名称",null,null));
        assertThat(roles.get(role.id()).roleCode()).endsWith("_edit");
        roles.replaceAuthorization(role.id(),List.of(new PageGrant(page.id(),List.of())));
        assertThat(roles.authorization(role.id()).grants().getFirst().menuActionIds()).isEmpty();
        roles.replaceAuthorization(role.id(),List.of());
        assertThat(repository.findRoleMenus(role.id())).isEmpty();
        roles.replaceAuthorization(role.id(),List.of(grant));
        var roleMenuIds = repository.findRoleMenus(role.id()).stream().map(row -> row.id()).toList();
        roles.delete(role.id());
        assertThat(repository.findById(role.id())).isNull();
        assertThat(repository.findRoleMenus(role.id())).isEmpty();
        assertThat(repository.findRoleActions(roleMenuIds)).isEmpty();
        menus.delete(page.id());
        roles.delete(otherRole.id());
        menus.delete(otherPage.id());
        menus.delete(root.id());
        assertThat(menuRepository.findById(root.id())).isNull();
    }
}
