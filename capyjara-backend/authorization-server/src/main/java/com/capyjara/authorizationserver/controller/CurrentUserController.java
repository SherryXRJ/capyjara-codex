package com.capyjara.authorizationserver.controller;

import com.capyjara.common.security.CurrentLoginUser;
import com.capyjara.common.security.LoginUser;
import com.capyjara.common.web.api.ApiResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class CurrentUserController {
    @GetMapping("/api/auth/me")
    public ApiResponse<LoginUser> currentUser(@CurrentLoginUser LoginUser user) {
        return ApiResponse.success(user);
    }
}
