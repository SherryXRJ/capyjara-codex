package com.capyjara.authorizationserver.controller.user;

import java.util.List;
import com.capyjara.authorizationserver.service.user.UserRoleService;
import com.capyjara.authorizationserver.web.ApiExceptionHandler;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class UserRoleControllerTest {
    @Test void bindsUserIdClearsRolesAndRejectsInvalidCollections() throws Exception {
        var service = mock(UserRoleService.class);
        when(service.getRoleIds(12)).thenReturn(List.of(2));
        var mvc = MockMvcBuilders.standaloneSetup(new UserRoleController(service))
                .setControllerAdvice(new ApiExceptionHandler()).build();
        mvc.perform(get("/api/admin/users/12/roles")).andExpect(jsonPath("$.data[0]").value(2));
        mvc.perform(put("/api/admin/users/12/roles").contentType("application/json").content("{\"roleIds\":[]}"))
                .andExpect(jsonPath("$.code").value(200));
        verify(service).assignRoles(12,List.of());
        for(String body : List.of("{}","{\"roleIds\":null}","{\"roleIds\":[null]}","{\"roleIds\":[0]}")) {
            mvc.perform(put("/api/admin/users/12/roles").contentType("application/json").content(body))
                    .andExpect(jsonPath("$.code").value(10001));
        }
        verify(service).getRoleIds(12);
        verifyNoMoreInteractions(service);
    }
}
