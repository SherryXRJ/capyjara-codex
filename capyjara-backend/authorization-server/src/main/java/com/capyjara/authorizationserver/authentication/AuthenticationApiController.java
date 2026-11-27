package com.capyjara.authorizationserver.authentication;

import com.capyjara.common.web.api.ApiResponse;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthenticationApiController {

    private final CaptchaChallengeService captchaChallengeService;

    public AuthenticationApiController(CaptchaChallengeService captchaChallengeService) {
        this.captchaChallengeService = captchaChallengeService;
    }

    @GetMapping("/captcha")
    public ResponseEntity<ApiResponse<CaptchaChallengeService.CaptchaChallenge>> captcha() {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.success(captchaChallengeService.createChallenge()));
    }

    @GetMapping("/csrf")
    public ResponseEntity<ApiResponse<CsrfToken>> csrf(CsrfToken csrfToken) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.success(csrfToken));
    }
}
