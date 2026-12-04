package com.capyjara.authorizationserver.controller.role;

import java.util.List;

import com.capyjara.authorizationserver.dto.role.RoleRequests.CreateRoleRequest;
import com.capyjara.authorizationserver.dto.role.RoleRequests.UpdateRoleRequest;
import com.capyjara.authorizationserver.dto.role.RoleRequests.RoleQuery;
import com.capyjara.authorizationserver.dto.role.RoleRequests.RoleStatusRequest;
import com.capyjara.authorizationserver.dto.role.RoleRequests.ReplaceAuthorizationRequest;
import com.capyjara.authorizationserver.dto.role.RoleResponses.RoleResponse;
import com.capyjara.authorizationserver.dto.role.RoleResponses.AuthorizationResponse;
import com.capyjara.authorizationserver.dto.role.RoleResponses.MenuOption;
import com.capyjara.authorizationserver.service.role.RoleManagementService;
import com.capyjara.common.web.api.ApiResponse;
import com.capyjara.common.web.api.page.PageResult;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/roles")
public class RoleManagementController {
    private final RoleManagementService service;

    public RoleManagementController(RoleManagementService service) {
         this.service = service;
     }

    @GetMapping
    public ApiResponse<PageResult<RoleResponse>> list(@Valid @ModelAttribute RoleQuery query) {
        return ApiResponse.success(service.list(query));
    }
    @GetMapping("/{roleId}")
    public ApiResponse<RoleResponse> get(@PathVariable("roleId") int roleId) {
        return ApiResponse.success(service.get(roleId));
    }
    @PostMapping
    public ApiResponse<RoleResponse> create(@Valid @RequestBody CreateRoleRequest request) {
        return ApiResponse.success(service.create(request));
    }
    @PutMapping("/{roleId}")
    public ApiResponse<RoleResponse> update(@PathVariable("roleId") int roleId, @Valid @RequestBody UpdateRoleRequest request) {
        return ApiResponse.success(service.update(roleId, request));
    }
    @PutMapping("/{roleId}/status")
    public ApiResponse<Void> status(@PathVariable("roleId") int roleId, @Valid @RequestBody RoleStatusRequest request) {
        service.setStatus(roleId, request.roleStatus());
        return ApiResponse.success(null);
    }
    @DeleteMapping("/{roleId}")
    public ApiResponse<Void> delete(@PathVariable("roleId") int roleId) {
        service.delete(roleId);
        return ApiResponse.success(null);
    }
    @GetMapping("/{roleId}/authorization-options")
    public ApiResponse<List<MenuOption>> options(@PathVariable("roleId") int roleId) {
        return ApiResponse.success(service.options(roleId));
    }
    @GetMapping("/{roleId}/authorization")
    public ApiResponse<AuthorizationResponse> authorization(@PathVariable("roleId") int roleId) {
        return ApiResponse.success(service.authorization(roleId));
    }
    @PutMapping("/{roleId}/authorization")
    public ApiResponse<Void> replaceAuthorization(@PathVariable("roleId") int roleId,
            @Valid @RequestBody ReplaceAuthorizationRequest request) {
        service.replaceAuthorization(roleId, request.grants());
        return ApiResponse.success(null);
    }
}
