package com.capyjara.authorizationserver.service.user;

import java.util.HashMap;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import com.capyjara.authorizationserver.dto.role.RoleRequests.CreateRoleRequest;
import com.capyjara.authorizationserver.service.role.RoleManagementService;
import com.capyjara.common.security.LoginUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = "authorization-server.dictionary.warmup-enabled=false")
@EnabledIfSystemProperty(named = "runExternalUserRoleValidation", matches = "true")
@Transactional
class UserRoleExternalStorageTest {
    @Autowired UserRoleService users;
    @Autowired RoleManagementService roles;
    @Autowired SqlSessionTemplate sqlSession;
    @Autowired PasswordEncoder passwordEncoder;

    @AfterEach void clear() { SecurityContextHolder.clearContext(); }

    @Test void assignsAndClearsRolesWithRealMysqlAndRollsBackAllFixtures() {
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                new LoginUser(1,"WEB","validation",null,null,Set.of(),Set.of()),null,List.of()));
        int firstUser = insertUser();
        int secondUser = insertUser();
        String code = "ur_" + UUID.randomUUID().toString().replace("-", "");
        int firstRole = roles.create(new CreateRoleRequest("WEB",code,"分配验证 A",null)).id();
        int secondRole = roles.create(new CreateRoleRequest("WEB",code+"_b","分配验证 B",null)).id();
        assertThat(users.getRoleIds(firstUser)).isEmpty();
        users.assignRoles(firstUser,List.of(firstRole));
        assertThat(users.getRoleIds(firstUser)).containsExactly(firstRole);
        users.assignRoles(firstUser,List.of(firstRole,secondRole));
        users.assignRoles(secondUser,List.of(secondRole));
        roles.setStatus(firstRole,"DISABLED");
        users.assignRoles(firstUser,List.of(firstRole,secondRole));
        assertThat(users.getRoleIds(firstUser)).containsExactlyInAnyOrder(firstRole,secondRole);
        users.assignRoles(firstUser,List.of(secondRole));
        assertThat(users.getRoleIds(firstUser)).containsExactly(secondRole);
        assertThat(users.getRoleIds(secondUser)).containsExactly(secondRole);
        roles.delete(secondRole);
        assertThat(users.getRoleIds(firstUser)).isEmpty();
        assertThat(users.getRoleIds(secondUser)).isEmpty();
        roles.setStatus(firstRole,"ENABLED");
        users.assignRoles(firstUser,List.of(firstRole));
        users.assignRoles(firstUser,List.of());
        assertThat(users.getRoleIds(firstUser)).isEmpty();
        roles.delete(firstRole);
    }

    private int insertUser() {
        var fixture = new HashMap<String,Object>();
        fixture.put("account","ur"+UUID.randomUUID().toString().replace("-", "").substring(0,12));
        fixture.put("passwordHash",passwordEncoder.encode(UUID.randomUUID().toString()));
        sqlSession.insert("com.capyjara.test.UserRoleFixtures.insertUser",fixture);
        return ((Number)fixture.get("id")).intValue();
    }
}
