package com.capyjara.authorizationserver.controller.user;

import java.util.List;

import com.capyjara.authorizationserver.dto.user.UserRoleRequest;
import com.capyjara.authorizationserver.service.user.UserRoleService;
import com.capyjara.common.web.api.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/users/{userId}/roles")
public class UserRoleController {
    private final UserRoleService service;

    public UserRoleController(UserRoleService service) {
        this.service = service;
    }

    @GetMapping
    public ApiResponse<List<Integer>> get(@PathVariable("userId") int userId) {
        return ApiResponse.success(service.getRoleIds(userId));
    }

    @PutMapping
    public ApiResponse<Void> assign(@PathVariable("userId") int userId, @Valid @RequestBody UserRoleRequest request) {
        service.assignRoles(userId, request.roleIds());
        return ApiResponse.success(null);
    }
}
