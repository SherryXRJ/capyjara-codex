package com.capyjara.authorizationserver.web;

import com.capyjara.common.web.api.ApiResponse;
import com.capyjara.common.web.api.CommonApiErrorCodeEnum;
import com.capyjara.authorizationserver.exception.dictionary.DictionaryApiException;
import com.capyjara.authorizationserver.exception.permission.PermissionActionApiException;
import com.capyjara.authorizationserver.exception.menu.MenuApiException;
import com.capyjara.authorizationserver.exception.role.RoleApiException;
import com.capyjara.authorizationserver.exception.user.UserRoleApiException;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.TypeMismatchException;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.BindException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.http.converter.HttpMessageNotReadableException;

@RestControllerAdvice(basePackages = "com.capyjara.authorizationserver")
public class ApiExceptionHandler {

    private static final Logger logger = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler({
        HttpMessageNotReadableException.class,
        BindException.class,
        TypeMismatchException.class,
        MethodArgumentNotValidException.class,
        HandlerMethodValidationException.class,
        MissingServletRequestParameterException.class
    })
    public ResponseEntity<ApiResponse<Void>> handleInvalidRequest(Exception exception) {
        return response(CommonApiErrorCodeEnum.INVALID_REQUEST);
    }

    @ExceptionHandler(DictionaryApiException.class)
    public ResponseEntity<ApiResponse<Void>> handleDictionaryException(
            DictionaryApiException exception, HttpServletRequest request) {
        logger.info("Dictionary request rejected: path={}, code={}",
                request.getRequestURI(), exception.getErrorCode().code());
        return ResponseEntity.ok()
                .body(ApiResponse.failure(exception.getErrorCode()));
    }

    @ExceptionHandler(PermissionActionApiException.class)
    public ResponseEntity<ApiResponse<Void>> handlePermissionActionException(
            PermissionActionApiException exception, HttpServletRequest request) {
        logger.info("Permission action request rejected: path={}, code={}",
                request.getRequestURI(), exception.getErrorCode().code());
        return ResponseEntity.ok().body(ApiResponse.failure(exception.getErrorCode()));
    }

    @ExceptionHandler(MenuApiException.class)
    public ResponseEntity<ApiResponse<Void>> handleMenuException(MenuApiException exception, HttpServletRequest request) {
        logger.info("Menu request rejected: path={}, code={}", request.getRequestURI(), exception.getErrorCode().code());
        return ResponseEntity.ok().body(ApiResponse.failure(exception.getErrorCode()));
    }

    @ExceptionHandler(RoleApiException.class)
    public ResponseEntity<ApiResponse<Void>> handleRoleException(RoleApiException exception, HttpServletRequest request) {
        logger.info("Role request rejected: path={}, code={}", request.getRequestURI(), exception.getErrorCode().code());
        return ResponseEntity.ok().body(ApiResponse.failure(exception.getErrorCode()));
    }

    @ExceptionHandler(UserRoleApiException.class)
    public ResponseEntity<ApiResponse<Void>> handleUserRoleException(UserRoleApiException exception, HttpServletRequest request) {
        logger.info("User role request rejected: path={}, code={}", request.getRequestURI(), exception.getErrorCode().code());
        return ResponseEntity.ok().body(ApiResponse.failure(exception.getErrorCode()));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> handleUnexpectedException(
            Exception exception, HttpServletRequest request) throws Exception {
        if (exception instanceof AuthenticationException || exception instanceof AccessDeniedException) {
            throw exception;
        }

        logger.error("Unhandled exception while processing API request: {}", request.getRequestURI(), exception);
        return response(CommonApiErrorCodeEnum.INTERNAL_ERROR);
    }

    private static ResponseEntity<ApiResponse<Void>> response(CommonApiErrorCodeEnum errorCode) {
        return ResponseEntity.status(errorCode == CommonApiErrorCodeEnum.INTERNAL_ERROR ? 500 : 200).body(ApiResponse.failure(errorCode));
    }
}
