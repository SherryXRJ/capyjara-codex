package com.capyjara.authorizationserver.controller.menu;

import com.capyjara.authorizationserver.service.menu.MenuManagementService;
import com.capyjara.authorizationserver.web.ApiExceptionHandler;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class MenuControllerTest {
    @Test
    void bindsIdsRejectsImmutableFieldsAndInvalidStatus() throws Exception {
        var service = mock(MenuManagementService.class);
        var mvc = MockMvcBuilders.standaloneSetup(new MenuManagementController(service))
                .setControllerAdvice(new ApiExceptionHandler()).build();
        mvc.perform(get("/api/admin/menus/12/actions")).andExpect(status().isOk());
        verify(service).getActions(12);
        mvc.perform(put("/api/admin/menus/12/actions").contentType("application/json")
                .content("{\"actionIds\":[]}")).andExpect(jsonPath("$.code").value(200));
        verify(service).replaceActions(12, java.util.List.of());
        mvc.perform(put("/api/admin/menus/12").contentType("application/json").content("""
                {"menuCode":"users","menuName":"用户","sortOrder":1,"menuType":"DIRECTORY"}
                """)).andExpect(jsonPath("$.code").value(10001));
        mvc.perform(put("/api/admin/menus/12").contentType("application/json").content("""
                {"menuCode":"users","menuName":"用户","sortOrder":1,"userType":"CLIENT"}
                """)).andExpect(jsonPath("$.code").value(10001));
        mvc.perform(put("/api/admin/menus/12/status").contentType("application/json")
                .content("{\"menuStatus\":\"BAD\"}")).andExpect(jsonPath("$.code").value(10001));
        mvc.perform(put("/api/admin/menus/12").contentType("application/json").content("""
                {"menuCode":"users","menuName":"用户","sortOrder":1,"parentId":99}
                """)).andExpect(jsonPath("$.code").value(10001));
        verify(service, never()).update(anyInt(), any());
        verify(service, never()).setStatus(anyInt(), any());
    }
}
