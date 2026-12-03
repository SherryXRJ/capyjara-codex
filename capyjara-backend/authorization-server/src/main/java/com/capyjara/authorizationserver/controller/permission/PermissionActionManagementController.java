package com.capyjara.authorizationserver.controller.permission;

import com.capyjara.authorizationserver.dto.permission.PermissionActionRequests.PermissionActionQuery;
import com.capyjara.authorizationserver.dto.permission.PermissionActionRequests.CreatePermissionActionRequest;
import com.capyjara.authorizationserver.dto.permission.PermissionActionRequests.UpdatePermissionActionRequest;
import com.capyjara.authorizationserver.dto.permission.PermissionActionResponses.PermissionActionResponse;
import com.capyjara.authorizationserver.service.permission.PermissionActionManagementService;
import com.capyjara.common.web.api.ApiResponse;
import com.capyjara.common.web.api.page.PageResult;
import jakarta.validation.Valid;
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
@RequestMapping("/api/admin/permission-actions")
public class PermissionActionManagementController {

    private final PermissionActionManagementService service;

    public PermissionActionManagementController(PermissionActionManagementService service) {
        this.service = service;
    }

    @GetMapping
    public ApiResponse<PageResult<PermissionActionResponse>> list(
            @Valid @ModelAttribute PermissionActionQuery query) {
        return ApiResponse.success(service.list(query));
    }

    @GetMapping("/{actionId}")
    public ApiResponse<PermissionActionResponse> get(@PathVariable("actionId") int actionId) {
        return ApiResponse.success(service.get(actionId));
    }

    @PostMapping
    public ApiResponse<PermissionActionResponse> create(
            @Valid @RequestBody CreatePermissionActionRequest request) {
        return ApiResponse.success(service.create(request));
    }

    @PutMapping("/{actionId}")
    public ApiResponse<PermissionActionResponse> update(
            @PathVariable("actionId") int actionId,
            @Valid @RequestBody UpdatePermissionActionRequest request) {
        return ApiResponse.success(service.update(actionId, request));
    }

    @DeleteMapping("/{actionId}")
    public ApiResponse<Void> delete(@PathVariable("actionId") int actionId) {
        service.delete(actionId);
        return ApiResponse.success(null);
    }
}
