package com.capyjara.authorizationserver.service.user;

import java.util.List;
import java.util.Set;
import com.capyjara.authorizationserver.entity.role.SysRoleEntity;
import com.capyjara.authorizationserver.exception.user.*;
import com.capyjara.authorizationserver.repository.user.UserRoleRepository;
import com.capyjara.common.security.LoginUser;
import org.junit.jupiter.api.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class UserRoleServiceTest {
    private final UserRoleRepository repository = mock(UserRoleRepository.class);
    private final UserRoleService service = new UserRoleService(repository);

    @BeforeEach void setup() {
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                new LoginUser(9,"WEB","tester",null,null,Set.of(),Set.of()),null,List.of()));
        when(repository.touchWebUser(1,9)).thenReturn(1);
        when(repository.existsWebUser(1)).thenReturn(true);
    }
    @AfterEach void clear() { SecurityContextHolder.clearContext(); }

    @Test void readsAssignmentsAndRejectsMissingUser() {
        when(repository.findRoleIds(1)).thenReturn(List.of(2,3));
        assertThat(service.getRoleIds(1)).containsExactly(2,3);
        assertError(() -> service.getRoleIds(404),UserRoleApiErrorCodeEnum.USER_NOT_FOUND);
        assertError(() -> service.assignRoles(404,List.of()),UserRoleApiErrorCodeEnum.USER_NOT_FOUND);
    }

    @Test void updatesOnlyDifferencesAndSupportsEmptySelection() {
        when(repository.findRoleIds(1)).thenReturn(List.of(2,3));
        when(repository.findRoles(List.of(2,4))).thenReturn(List.of(role(2,"WEB","ENABLED"),role(4,"WEB","ENABLED")));
        service.assignRoles(1,List.of(2,4));
        verify(repository).updateAssignments(1,List.of(3),List.of(4),9);
        service.assignRoles(1,List.of());
        verify(repository).updateAssignments(1,List.of(2,3),List.of(),9);
    }

    @Test void rejectsDuplicateOrMissingOrForeignRoles() {
        assertError(() -> service.assignRoles(1,List.of(2,2)),UserRoleApiErrorCodeEnum.DUPLICATE_ROLE_SELECTION);
        when(repository.findRoles(List.of(2))).thenReturn(List.of());
        assertError(() -> service.assignRoles(1,List.of(2)),UserRoleApiErrorCodeEnum.INVALID_USER_ROLE);
        when(repository.findRoles(List.of(2))).thenReturn(List.of(role(2,"CLIENT","ENABLED")));
        assertError(() -> service.assignRoles(1,List.of(2)),UserRoleApiErrorCodeEnum.INVALID_USER_ROLE);
        verify(repository,never()).updateAssignments(anyInt(),anyList(),anyList(),anyInt());
    }

    @Test void refusesNewDisabledRoleButPreservesExistingDisabledRole() {
        when(repository.findRoles(List.of(2))).thenReturn(List.of(role(2,"WEB","DISABLED")));
        assertError(() -> service.assignRoles(1,List.of(2)),UserRoleApiErrorCodeEnum.ROLE_DISABLED);
        when(repository.findRoleIds(1)).thenReturn(List.of(2));
        service.assignRoles(1,List.of(2));
        verify(repository).updateAssignments(1,List.of(),List.of(),9);
    }

    @Test void clientIdentityCannotAssignWebRoles() {
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                new LoginUser(9,"CLIENT","tester",null,null,Set.of(),Set.of()),null,List.of()));
        assertThatThrownBy(() -> service.assignRoles(1,List.of())).isInstanceOf(org.springframework.security.access.AccessDeniedException.class);
        verifyNoInteractions(repository);
    }

    private SysRoleEntity role(int id,String type,String status) {
        var role = new SysRoleEntity();role.setId(id);role.setUserType(type);role.setRoleStatus(status);return role;
    }
    private void assertError(Runnable call,UserRoleApiErrorCodeEnum code) {
        assertThatThrownBy(call::run).isInstanceOfSatisfying(UserRoleApiException.class,ex -> assertThat(ex.getErrorCode()).isEqualTo(code));
    }
}
