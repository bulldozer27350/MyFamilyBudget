package com.moe.myfamilybudget.config;

import java.util.Map;
import java.util.UUID;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.fasterxml.jackson.databind.JsonNode;
import com.moe.myfamilybudget.api.model.BudgetDataDto;
import com.moe.myfamilybudget.application.snapshot.WorkspaceSnapshotEnvelope;
import com.moe.myfamilybudget.application.snapshot.WorkspaceSnapshotTransferService;
import com.moe.myfamilybudget.domain.identity.api.EmailAddress;
import com.moe.myfamilybudget.domain.identity.api.IdentityRegistrationService;
import com.moe.myfamilybudget.domain.identity.api.IdentityRegistrationService.RegistrationResult;
import com.moe.myfamilybudget.domain.identity.api.auth.PasswordHasherPort;
import com.moe.myfamilybudget.domain.identity.core.auth.AccountRecoveryService;
import com.moe.myfamilybudget.domain.identity.core.auth.PasswordPolicyValidator;
import com.moe.myfamilybudget.domain.identity.core.auth.SessionService;

/**
 * Endpoints REST de base pour le mode {@code MULTI_USER} (inscription, déconnexion,
 * export/import JSON versionné avec confirmation explicite).
 *
 * <p>Le cookie de session {@code MFB_SESSION} est strictement technique ({@code HttpOnly},
 * {@code SameSite=Lax}, {@code Secure} configurable pour le HTTPS en production) et
 * exempté de bandeau de consentement CNIL.</p>
 */
@RestController
@ConditionalOnProperty(name = "myfamilybudget.deployment.mode", havingValue = "MULTI_USER")
public class MultiUserAccountController {

    private final IdentityRegistrationService registrationService;
    private final PasswordHasherPort passwordHasher;
    private final SessionService sessionService;
    private final WorkspaceSnapshotTransferService snapshotTransferService;
    private final boolean cookieSecure;
    private final AccountRecoveryService recoveryService;
    private final AccountMailer mailer;

    public MultiUserAccountController(
            IdentityRegistrationService registrationService,
            PasswordHasherPort passwordHasher,
            SessionService sessionService,
            WorkspaceSnapshotTransferService snapshotTransferService,
            @Value("${myfamilybudget.security.cookie-secure:true}") boolean cookieSecure,
            AccountRecoveryService recoveryService,
            AccountMailer mailer) {
        this.recoveryService = recoveryService;
        this.mailer = mailer;
        this.registrationService = registrationService;
        this.passwordHasher = passwordHasher;
        this.sessionService = sessionService;
        this.snapshotTransferService = snapshotTransferService;
        this.cookieSecure = cookieSecure;
    }

    @PostMapping("/auth/register")
    public ResponseEntity<Map<String, Object>> register(@RequestBody RegisterRequest request) {
        EmailAddress email = new EmailAddress(request.email());
        PasswordPolicyValidator.validate(request.password());
        String passwordHash = passwordHasher.hash(request.password());
        RegistrationResult result = registrationService.registerWithNewWorkspace(
                email, passwordHash, request.workspaceName());
        mailer.sendEmailVerification(email.value(),
                recoveryService.issueEmailVerification(result.user().id()));
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of(
                "userId", result.user().id(),
                "workspaceId", result.workspace().id(),
                "emailVerified", result.user().emailVerified()));
    }

    @PostMapping("/auth/logout")
    public ResponseEntity<Void> logout(HttpServletRequest request, HttpServletResponse response) {
        String rawToken = extractCookie(request, SessionAuthenticationFilter.SESSION_COOKIE_NAME);
        if (rawToken != null) {
            sessionService.logout(rawToken);
        }
        ResponseCookie cleared = ResponseCookie.from(SessionAuthenticationFilter.SESSION_COOKIE_NAME, "")
                .httpOnly(true)
                .secure(cookieSecure)
                .sameSite("Lax")
                .path("/")
                .maxAge(0)
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cleared.toString());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/auth/me")
    public ResponseEntity<Map<String, UUID>> me(Authentication authentication) {
        if (authentication == null
                || !(authentication.getPrincipal() instanceof SessionAuthenticationFilter.AuthenticatedPrincipal principal)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        return ResponseEntity.ok(Map.of(
                "userId", principal.userId(),
                "workspaceId", principal.workspaceId(),
                "sessionId", principal.sessionId()));
    }

    @GetMapping("/workspaces/snapshot/export")
    public WorkspaceSnapshotEnvelope exportSnapshot() {
        return snapshotTransferService.exportEnvelope(DeploymentMode.MULTI_USER.name());
    }

    @PostMapping("/workspaces/snapshot/import")
    public BudgetDataDto importSnapshot(
            @RequestBody JsonNode body,
            @RequestParam(name = "confirmReplace", defaultValue = "false") boolean confirmReplace) {
        return snapshotTransferService.importAny(body, confirmReplace);
    }

    private static String extractCookie(HttpServletRequest request, String name) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        for (Cookie cookie : cookies) {
            if (name.equals(cookie.getName())) {
                return cookie.getValue();
            }
        }
        return null;
    }

    public record RegisterRequest(String email, String password, String workspaceName) {
    }
}
