package com.capyjara.authorizationserver.service.menu;

import java.util.*;
import com.capyjara.authorizationserver.dto.menu.MenuRequests.*;
import com.capyjara.authorizationserver.mapper.permission.SysPermissionActionMapper;
import com.capyjara.authorizationserver.repository.menu.MenuRepository;
import com.capyjara.common.security.LoginUser;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.annotation.Transactional;
import static org.assertj.core.api.Assertions.*;

@SpringBootTest(properties = "authorization-server.dictionary.warmup-enabled=false")
@EnabledIfSystemProperty(named = "runExternalMenuValidation", matches = "true")
@Transactional
class MenuExternalStorageTest {
    @Autowired MenuManagementService service;
    @Autowired MenuRepository repository;
    @Autowired SysPermissionActionMapper actionMapper;

    @AfterEach void clear() { SecurityContextHolder.clearContext(); }

    @Test
    void realMysqlCrudAndReplacementRollbackAfterTest() {
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                new LoginUser(1,"WEB","validation","联调",null,Set.of(),Set.of()), null, List.of()));
        String code = "validation_" + UUID.randomUUID().toString().replace("-", "");
        var directory = service.create(new CreateMenuRequest("WEB",null,code,"验证目录","DIRECTORY",null,null,null,0));
        var page = service.create(new CreateMenuRequest("WEB",directory.id(),code+"_page","验证页面","PAGE","/validation","validation:"+code,null,1));
        assertThat(service.get(page.id()).parentId()).isEqualTo(directory.id());
        var actions = actionMapper.selectPageByCondition(new Page<>(1,100),null,null).getRecords();
        assertThat(actions).isNotEmpty();
        int actionId = actions.getFirst().getId();
        service.replaceActions(page.id(),List.of(actionId));
        assertThat(service.getActions(page.id())).containsExactly(actionId);
        service.replaceActions(page.id(),List.of(actionId));
        assertThat(service.getActions(page.id())).containsExactly(actionId);
        service.update(page.id(),new UpdateMenuRequest(directory.id(),code+"_edit","改名","/changed","validation:"+code+"_edit",null,2,null,null));
        assertThat(service.get(page.id()).menuCode()).endsWith("_edit");
        service.setStatus(page.id(),"DISABLED");
        assertThat(service.get(page.id()).menuStatus()).isEqualTo("DISABLED");
        service.delete(page.id());
        assertThat(repository.findById(page.id())).isNull();
        assertThat(repository.findActionIds(page.id())).isEmpty();
        service.delete(directory.id());
        assertThat(repository.findById(directory.id())).isNull();
    }
}
