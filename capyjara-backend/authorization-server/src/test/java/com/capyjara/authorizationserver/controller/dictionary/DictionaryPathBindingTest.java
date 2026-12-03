package com.capyjara.authorizationserver.controller.dictionary;

import com.capyjara.authorizationserver.dto.dictionary.DictionaryResponses.DictionaryTypeResponse;
import com.capyjara.authorizationserver.dto.dictionary.DictionaryResponses.DictionaryValueResponse;
import com.capyjara.authorizationserver.service.dictionary.DictionaryManagementService;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class DictionaryPathBindingTest {
    @Test
    void bindsTypeAndValueIdsFromHttpPaths() throws Exception {
        var service = mock(DictionaryManagementService.class);
        when(service.getType(1)).thenReturn(new DictionaryTypeResponse(1, "STATUS", "状态", null, "YES"));
        when(service.getValue(1, 2)).thenReturn(new DictionaryValueResponse(2, 1, "ENABLED", "启用", 1, "YES"));
        var mvc = MockMvcBuilders.standaloneSetup(new DictionaryManagementController(service)).build();
        mvc.perform(get("/api/admin/dictionaries/1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.id").value(1));
        mvc.perform(get("/api/admin/dictionaries/1/values/2"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.id").value(2));
        verify(service).getType(1);
        verify(service).getValue(1, 2);
    }
}
