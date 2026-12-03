package com.capyjara.authorizationserver.controller.dictionary;

import com.capyjara.authorizationserver.dto.dictionary.DictionaryRequests.CreateDictionaryTypeRequest;
import com.capyjara.authorizationserver.dto.dictionary.DictionaryRequests.CreateDictionaryValueRequest;
import com.capyjara.authorizationserver.dto.dictionary.DictionaryRequests.DictionaryTypeQuery;
import com.capyjara.authorizationserver.dto.dictionary.DictionaryRequests.DictionaryValueQuery;
import com.capyjara.authorizationserver.dto.dictionary.DictionaryRequests.UpdateDictionaryTypeRequest;
import com.capyjara.authorizationserver.dto.dictionary.DictionaryRequests.UpdateDictionaryValueRequest;
import com.capyjara.authorizationserver.dto.dictionary.DictionaryResponses.DictionaryTypeResponse;
import com.capyjara.authorizationserver.dto.dictionary.DictionaryResponses.DictionaryValueResponse;
import com.capyjara.authorizationserver.service.dictionary.DictionaryManagementService;
import com.capyjara.common.web.api.ApiResponse;
import com.capyjara.common.web.api.page.PageResult;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/dictionaries")
public class DictionaryManagementController {

    private final DictionaryManagementService dictionaryManagementService;

    public DictionaryManagementController(DictionaryManagementService dictionaryManagementService) {
        this.dictionaryManagementService = dictionaryManagementService;
    }

    @GetMapping
    public ApiResponse<PageResult<DictionaryTypeResponse>> listTypes(
            @Valid @ModelAttribute DictionaryTypeQuery query) {
        return ApiResponse.success(dictionaryManagementService.listTypes(query));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<DictionaryTypeResponse>> createType(
            @Valid @RequestBody CreateDictionaryTypeRequest request) {
        return ResponseEntity.ok()
                .body(ApiResponse.success(dictionaryManagementService.createType(request)));
    }

    @GetMapping("/{dictTypeId}")
    public ApiResponse<DictionaryTypeResponse> getType(@PathVariable("dictTypeId") int dictTypeId) {
        return ApiResponse.success(dictionaryManagementService.getType(dictTypeId));
    }

    @PutMapping("/{dictTypeId}")
    public ApiResponse<DictionaryTypeResponse> updateType(
            @PathVariable("dictTypeId") int dictTypeId,
            @Valid @RequestBody UpdateDictionaryTypeRequest request) {
        return ApiResponse.success(dictionaryManagementService.updateType(dictTypeId, request));
    }

    @DeleteMapping("/{dictTypeId}")
    public ApiResponse<Void> deleteType(@PathVariable("dictTypeId") int dictTypeId) {
        dictionaryManagementService.deleteType(dictTypeId);
        return ApiResponse.success(null);
    }

    @GetMapping("/{dictTypeId}/values")
    public ApiResponse<PageResult<DictionaryValueResponse>> listValues(
            @PathVariable("dictTypeId") int dictTypeId,
            @Valid @ModelAttribute DictionaryValueQuery query) {
        return ApiResponse.success(dictionaryManagementService.listValues(dictTypeId, query));
    }

    @PostMapping("/{dictTypeId}/values")
    public ResponseEntity<ApiResponse<DictionaryValueResponse>> createValue(
            @PathVariable("dictTypeId") int dictTypeId,
            @Valid @RequestBody CreateDictionaryValueRequest request) {
        return ResponseEntity.ok()
                .body(ApiResponse.success(dictionaryManagementService.createValue(dictTypeId, request)));
    }

    @GetMapping("/{dictTypeId}/values/{dictValueId}")
    public ApiResponse<DictionaryValueResponse> getValue(
            @PathVariable("dictTypeId") int dictTypeId, @PathVariable("dictValueId") int dictValueId) {
        return ApiResponse.success(dictionaryManagementService.getValue(dictTypeId, dictValueId));
    }

    @PutMapping("/{dictTypeId}/values/{dictValueId}")
    public ApiResponse<DictionaryValueResponse> updateValue(
            @PathVariable("dictTypeId") int dictTypeId,
            @PathVariable("dictValueId") int dictValueId,
            @Valid @RequestBody UpdateDictionaryValueRequest request) {
        return ApiResponse.success(
                dictionaryManagementService.updateValue(dictTypeId, dictValueId, request));
    }

    @DeleteMapping("/{dictTypeId}/values/{dictValueId}")
    public ApiResponse<Void> deleteValue(
            @PathVariable("dictTypeId") int dictTypeId, @PathVariable("dictValueId") int dictValueId) {
        dictionaryManagementService.deleteValue(dictTypeId, dictValueId);
        return ApiResponse.success(null);
    }
}
