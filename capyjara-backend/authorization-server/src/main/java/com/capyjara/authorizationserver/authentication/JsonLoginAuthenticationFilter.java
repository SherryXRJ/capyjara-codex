package com.capyjara.authorizationserver.authentication;

import java.io.IOException;

import com.capyjara.authorizationserver.oauth2.AuthorizationServerUserPrincipal;
import com.capyjara.common.web.api.ApiErrorCode;
import com.capyjara.common.web.api.ApiResponse;
import com.capyjara.common.web.api.CommonApiErrorCodeEnum;
import com.fasterxml.jackson.annotation.JsonInclude;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.InternalAuthenticationServiceException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.web.authentication.AbstractAuthenticationProcessingFilter;
import org.springframework.security.web.authentication.session.ChangeSessionIdAuthenticationStrategy;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.savedrequest.HttpSessionRequestCache;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

public class JsonLoginAuthenticationFilter extends AbstractAuthenticationProcessingFilter {

    private final ObjectMapper objectMapper;
    private final CaptchaChallengeService captchaChallengeService;

    public JsonLoginAuthenticationFilter(
            AuthenticationManager authenticationManager,
            ObjectMapper objectMapper,
            CaptchaChallengeService captchaChallengeService) {
        super(PathPatternRequestMatcher.pathPattern(HttpMethod.POST, "/api/auth/login"), authenticationManager);
        this.objectMapper = objectMapper;
        this.captchaChallengeService = captchaChallengeService;
        setSessionAuthenticationStrategy(new ChangeSessionIdAuthenticationStrategy());
        setSecurityContextRepository(new HttpSessionSecurityContextRepository());
        setAuthenticationSuccessHandler((request, response, authentication) -> {
            response.setStatus(HttpStatus.OK.value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            if (!(authentication.getPrincipal() instanceof AuthorizationServerUserPrincipal identity)
                    || !(authentication.getPrincipal() instanceof UserDetails userDetails)) {
                throw new IllegalStateException("Authenticated principal does not implement the user contracts");
            }
            HttpSessionRequestCache requestCache = new HttpSessionRequestCache();
            var savedRequest = requestCache.getRequest(request, response);
            String continueUrl = null;
            if (savedRequest != null) {
                continueUrl = savedRequest.getRedirectUrl();
                requestCache.removeRequest(request, response);
            }
            objectMapper.writeValue(response.getOutputStream(), ApiResponse.success(new LoginSuccessData(
                    identity.userId(), userDetails.getUsername(), identity.displayName(), continueUrl)));
        });
        setAuthenticationFailureHandler((request, response, exception) -> {
            ApiErrorCode errorCode = mapErrorCode(exception);
            response.setStatus(errorCode == CommonApiErrorCodeEnum.INTERNAL_ERROR ? 500 : 200);
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            objectMapper.writeValue(response.getOutputStream(), ApiResponse.failure(errorCode));
        });
    }

    @Override
    public Authentication attemptAuthentication(
            jakarta.servlet.http.HttpServletRequest request,
            jakarta.servlet.http.HttpServletResponse response) throws AuthenticationException, IOException {
        LoginRequest loginRequest;
        try {
            loginRequest = objectMapper.readValue(request.getInputStream(), LoginRequest.class);
        } catch (IOException | JacksonException exception) {
            throw new InvalidLoginRequestException(exception);
        }
        if (loginRequest == null) {
            throw new InvalidLoginRequestException();
        }
        if (loginRequest.account() == null || loginRequest.account().isBlank()
                || loginRequest.password() == null || loginRequest.password().isBlank()) {
            throw new InvalidLoginRequestException();
        }
        try {
            if (!captchaChallengeService.consumeAnswer(loginRequest.captchaId(), loginRequest.captchaCode())) {
                throw new CaptchaInvalidException();
            }
        } catch (org.springframework.dao.DataAccessException exception) {
            throw new InternalAuthenticationServiceException("CAPTCHA storage unavailable", exception);
        }
        UsernamePasswordAuthenticationToken authenticationRequest = UsernamePasswordAuthenticationToken.unauthenticated(
                loginRequest.account(), loginRequest.password());
        authenticationRequest.setDetails(authenticationDetailsSource.buildDetails(request));
        try {
            return getAuthenticationManager().authenticate(authenticationRequest);
        } catch (org.springframework.dao.DataAccessException exception) {
            throw new InternalAuthenticationServiceException("Authentication storage unavailable", exception);
        }
    }

    private record LoginRequest(String account, String password, String captchaId, String captchaCode) {}

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private record LoginSuccessData(int userId, String account, String displayName, String continueUrl) {}

    private static ApiErrorCode mapErrorCode(AuthenticationException exception) {
        if (exception instanceof InvalidLoginRequestException) {
            return CommonApiErrorCodeEnum.INVALID_REQUEST;
        }
        if (exception instanceof CaptchaInvalidException) {
            return AuthenticationApiErrorCodeEnum.CAPTCHA_INVALID;
        }
        if (exception instanceof LockedException) {
            return AuthenticationApiErrorCodeEnum.ACCOUNT_LOCKED;
        }
        if (exception instanceof DisabledException) {
            return AuthenticationApiErrorCodeEnum.ACCOUNT_DISABLED;
        }
        if (exception instanceof BadCredentialsException) {
            return AuthenticationApiErrorCodeEnum.INVALID_CREDENTIALS;
        }
        return CommonApiErrorCodeEnum.INTERNAL_ERROR;
    }
}
