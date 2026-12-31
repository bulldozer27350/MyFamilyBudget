package com.moe.myfamilybudget.config;

import java.util.Map;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.moe.myfamilybudget.domain.identity.api.auth.AccountNotVerifiedException;
import com.moe.myfamilybudget.domain.identity.api.auth.InvalidCredentialsException;
import com.moe.myfamilybudget.domain.identity.api.auth.InvalidOrExpiredTokenException;
import com.moe.myfamilybudget.domain.identity.api.auth.MfaRequiredException;
import com.moe.myfamilybudget.domain.identity.api.auth.TooManyLoginAttemptsException;
import com.moe.myfamilybudget.domain.identity.api.auth.WeakPasswordException;
import com.moe.myfamilybudget.domain.identity.api.auth.WorkspaceAlreadyLockedException;
import com.moe.myfamilybudget.domain.identity.api.EmailAlreadyInUseException;

/**
 * Traduit les exceptions d'identité en codes HTTP, avant le filet générique
 * {@code GlobalExceptionHandler}.
 */
@RestControllerAdvice(assignableTypes = {MultiUserAuthController.class, MultiUserAccountController.class})
@Order(Ordered.HIGHEST_PRECEDENCE)
public class MultiUserAuthExceptionHandler {

    @ExceptionHandler(EmailAlreadyInUseException.class)
    public ResponseEntity<Map<String, String>> handle(EmailAlreadyInUseException e) {
        return error(HttpStatus.CONFLICT, "EMAIL_ALREADY_IN_USE", e);
    }

    @ExceptionHandler(InvalidCredentialsException.class)
    public ResponseEntity<Map<String, String>> handle(InvalidCredentialsException e) {
        return error(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", e);
    }

    @ExceptionHandler(MfaRequiredException.class)
    public ResponseEntity<Map<String, String>> handle(MfaRequiredException e) {
        return error(HttpStatus.UNAUTHORIZED, "MFA_REQUIRED", e);
    }

    @ExceptionHandler(AccountNotVerifiedException.class)
    public ResponseEntity<Map<String, String>> handle(AccountNotVerifiedException e) {
        return error(HttpStatus.FORBIDDEN, "EMAIL_NOT_VERIFIED", e);
    }

    @ExceptionHandler(TooManyLoginAttemptsException.class)
    public ResponseEntity<Map<String, String>> handle(TooManyLoginAttemptsException e) {
        return error(HttpStatus.TOO_MANY_REQUESTS, "TOO_MANY_ATTEMPTS", e);
    }

    @ExceptionHandler(WorkspaceAlreadyLockedException.class)
    public ResponseEntity<Map<String, String>> handle(WorkspaceAlreadyLockedException e) {
        return error(HttpStatus.CONFLICT, "WORKSPACE_LOCKED", e);
    }

    @ExceptionHandler(InvalidOrExpiredTokenException.class)
    public ResponseEntity<Map<String, String>> handle(InvalidOrExpiredTokenException e) {
        return error(HttpStatus.BAD_REQUEST, "INVALID_TOKEN", e);
    }

    @ExceptionHandler(WeakPasswordException.class)
    public ResponseEntity<Map<String, String>> handle(WeakPasswordException e) {
        return error(HttpStatus.BAD_REQUEST, "WEAK_PASSWORD", e);
    }

    private static ResponseEntity<Map<String, String>> error(HttpStatus status, String code, RuntimeException e) {
        return ResponseEntity.status(status).body(Map.of("code", code, "message", e.getMessage()));
    }
}
