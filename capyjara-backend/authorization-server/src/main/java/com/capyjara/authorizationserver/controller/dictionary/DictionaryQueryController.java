package com.capyjara.authorizationserver.controller.dictionary;

import java.util.List;
import java.util.Map;

import com.capyjara.authorizationserver.dto.dictionary.DictionaryResponses.DictionaryOptionResponse;
import com.capyjara.authorizationserver.service.dictionary.DictionaryQueryService;
import com.capyjara.common.web.api.ApiResponse;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class DictionaryQueryController {

    private final DictionaryQueryService dictionaryQueryService;

    public DictionaryQueryController(DictionaryQueryService dictionaryQueryService) {
        this.dictionaryQueryService = dictionaryQueryService;
    }

    @GetMapping("/api/dictionaries")
    public ResponseEntity<ApiResponse<Map<String, List<DictionaryOptionResponse>>>> getOptions(
            @RequestParam("codes") @NotEmpty @Size(max = 50)
                    List<@NotBlank @Size(max = 64) @Pattern(regexp = "[A-Z][A-Z0-9_]*") String> codes) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.success(dictionaryQueryService.getOptions(codes)));
    }
}
