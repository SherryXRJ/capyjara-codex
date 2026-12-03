package com.capyjara.authorizationserver.controller.menu;

import java.util.List;

import com.capyjara.authorizationserver.dto.menu.MenuRequests.CreateMenuRequest;
import com.capyjara.authorizationserver.dto.menu.MenuRequests.MenuActionsRequest;
import com.capyjara.authorizationserver.dto.menu.MenuRequests.MenuQuery;
import com.capyjara.authorizationserver.dto.menu.MenuRequests.MenuStatusRequest;
import com.capyjara.authorizationserver.dto.menu.MenuRequests.UpdateMenuRequest;
import com.capyjara.authorizationserver.dto.menu.MenuResponse;
import com.capyjara.authorizationserver.service.menu.MenuManagementService;
import com.capyjara.common.web.api.ApiResponse;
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
@RequestMapping("/api/admin/menus")
public class MenuManagementController {
    private final MenuManagementService service;

    public MenuManagementController(MenuManagementService service) {
        this.service = service;
    }

    @GetMapping
    public ApiResponse<List<MenuResponse>> tree(@Valid @ModelAttribute MenuQuery query) {
        return ApiResponse.success(service.tree(query));
    }

    @GetMapping("/{menuId}")
    public ApiResponse<MenuResponse> get(@PathVariable("menuId") int menuId) {
        return ApiResponse.success(service.get(menuId));
    }

    @PostMapping
    public ApiResponse<MenuResponse> create(@Valid @RequestBody CreateMenuRequest request) {
        return ApiResponse.success(service.create(request));
    }

    @PutMapping("/{menuId}")
    public ApiResponse<MenuResponse> update(@PathVariable("menuId") int menuId, @Valid @RequestBody UpdateMenuRequest request) {
        return ApiResponse.success(service.update(menuId, request));
    }

    @PutMapping("/{menuId}/status")
    public ApiResponse<Void> setStatus(@PathVariable("menuId") int menuId, @Valid @RequestBody MenuStatusRequest request) {
        service.setStatus(menuId, request.menuStatus());
        return ApiResponse.success(null);
    }

    @DeleteMapping("/{menuId}")
    public ApiResponse<Void> delete(@PathVariable("menuId") int menuId) {
        service.delete(menuId);
        return ApiResponse.success(null);
    }

    @GetMapping("/{menuId}/actions")
    public ApiResponse<List<Integer>> actions(@PathVariable("menuId") int menuId) {
        return ApiResponse.success(service.getActions(menuId));
    }

    @PutMapping("/{menuId}/actions")
    public ApiResponse<Void> replaceActions(@PathVariable("menuId") int menuId, @Valid @RequestBody MenuActionsRequest request) {
        service.replaceActions(menuId, request.actionIds());
        return ApiResponse.success(null);
    }
}
