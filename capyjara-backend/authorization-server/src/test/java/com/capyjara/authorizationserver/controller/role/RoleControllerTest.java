package com.capyjara.authorizationserver.controller.role;

import java.util.List;
import com.capyjara.authorizationserver.service.role.RoleManagementService;
import com.capyjara.authorizationserver.web.ApiExceptionHandler;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class RoleControllerTest {
    @Test void bindsRoleIdsClearsAuthorizationAndRejectsInvalidInputs() throws Exception {
        var service = mock(RoleManagementService.class);
        var mvc = MockMvcBuilders.standaloneSetup(new RoleManagementController(service))
                .setControllerAdvice(new ApiExceptionHandler()).build();
        mvc.perform(get("/api/admin/roles/12/authorization-options")).andExpect(status().isOk());
        verify(service).options(12);
        mvc.perform(put("/api/admin/roles/12/authorization").contentType("application/json")
                .content("{\"grants\":[]}")).andExpect(jsonPath("$.code").value(200));
        verify(service).replaceAuthorization(12,List.of());
        mvc.perform(put("/api/admin/roles/12").contentType("application/json").content("""
                {"roleCode":"editor","roleName":"编辑","userType":"CLIENT"}
                """)).andExpect(jsonPath("$.code").value(10001));
        mvc.perform(put("/api/admin/roles/12/authorization").contentType("application/json")
                .content("{\"grants\":[{\"menuId\":1,\"menuActionIds\":[null]}]}"))
                .andExpect(jsonPath("$.code").value(10001));
        verify(service,never()).update(anyInt(),any());
    }
}
