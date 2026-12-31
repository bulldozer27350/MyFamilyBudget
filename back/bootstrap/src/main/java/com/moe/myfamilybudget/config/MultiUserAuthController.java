package com.moe.myfamilybudget.config;

import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.moe.myfamilybudget.domain.identity.api.IdentityUser;
import com.moe.myfamilybudget.domain.identity.api.IdentityUserRepositoryPort;
import com.moe.myfamilybudget.domain.identity.core.auth.AccountRecoveryService;
import com.moe.myfamilybudget.domain.identity.core.auth.LoginService;
import com.moe.myfamilybudget.domain.identity.core.auth.MfaService;

/**
 * Connexion, validation d'e-mail, mot de passe oublié et double authentification ({@code MULTI_USER}).
 */
@RestController
@ConditionalOnProperty(name = "myfamilybudget.deployment.mode", havingValue = "MULTI_USER")
public class MultiUserAuthController {

    private final LoginService loginService;
    private final AccountRecoveryService recoveryService;
    private final AccountMailer mailer;
    private final MfaService mfaService;
    private final IdentityUserRepositoryPort users;
    private final boolean cookieSecure;

    public MultiUserAuthController(LoginService loginService,
                                   AccountRecoveryService recoveryService,
                                   AccountMailer mailer,
                                   MfaService mfaService,
                                   IdentityUserRepositoryPort users,
                                   @Value("${myfamilybudget.security.cookie-secure:true}") boolean cookieSecure) {
        this.loginService = loginService;
        this.recoveryService = recoveryService;
        this.mailer = mailer;
        this.mfaService = mfaService;
        this.users = users;
        this.cookieSecure = cookieSecure;
    }

    @PostMapping("/auth/login")
    public ResponseEntity<Map<String, Object>> login(@RequestBody LoginRequest request) {
        LoginService.LoginResult result = loginService.login(
                request.email(), request.password(), request.mfaCode(), request.forceReplace());
        ResponseCookie cookie = ResponseCookie.from(SessionAuthenticationFilter.SESSION_COOKIE_NAME, result.rawToken())
                .httpOnly(true)
                .secure(cookieSecure)
                .sameSite("Lax")
                .path("/")
                .build();
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie.toString())
                .body(Map.of("userId", result.userId(), "workspaceId", result.workspaceId()));
    }

    @PostMapping("/auth/verify-email")
    public ResponseEntity<Void> verifyEmail(@RequestBody TokenRequest request) {
        recoveryService.verifyEmail(request.token());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/auth/verify-email/resend")
    public ResponseEntity<Void> resendVerification(@RequestBody EmailRequest request) {
        recoveryService.requestEmailVerification(request.email())
                .ifPresent(token -> mailer.sendEmailVerification(request.email(), token));
        return ResponseEntity.accepted().build();
    }

    @PostMapping("/auth/password-reset/request")
    public ResponseEntity<Void> requestPasswordReset(@RequestBody EmailRequest request) {
        recoveryService.requestPasswordReset(request.email())
                .ifPresent(token -> mailer.sendPasswordReset(request.email(), token));
        return ResponseEntity.accepted().build();
    }

    @PostMapping("/auth/password-reset/confirm")
    public ResponseEntity<Void> confirmPasswordReset(@RequestBody PasswordResetRequest request) {
        recoveryService.resetPassword(request.token(), request.password());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/auth/mfa/enroll")
    public ResponseEntity<MfaService.Enrollment> enrollMfa(Authentication authentication) {
        IdentityUser user = users.findById(principal(authentication).userId()).orElseThrow();
        if (mfaService.isEnabled(user.id())) {
            // Ne jamais remplacer un secret actif sans désactivation préalable (avec code).
            return ResponseEntity.status(HttpStatus.CONFLICT).build();
        }
        return ResponseEntity.ok(mfaService.beginEnrollment(user.id(), "MyFamilyBudget", user.email().value()));
    }

    @PostMapping("/auth/mfa/confirm")
    public Map<String, List<String>> confirmMfa(Authentication authentication, @RequestBody CodeRequest request) {
        return Map.of("recoveryCodes",
                mfaService.confirmAndEnable(principal(authentication).userId(), request.code()));
    }

    @PostMapping("/auth/mfa/disable")
    public ResponseEntity<Void> disableMfa(Authentication authentication, @RequestBody CodeRequest request) {
        var userId = principal(authentication).userId();
        if (!mfaService.verifySecondFactor(userId, request.code())) {
            throw new IllegalArgumentException("Code de double authentification invalide.");
        }
        mfaService.disable(userId);
        return ResponseEntity.noContent().build();
    }

    private static SessionAuthenticationFilter.AuthenticatedPrincipal principal(Authentication authentication) {
        return (SessionAuthenticationFilter.AuthenticatedPrincipal) authentication.getPrincipal();
    }

    public record LoginRequest(String email, String password, String mfaCode, boolean forceReplace) {
    }

    public record TokenRequest(String token) {
    }

    public record EmailRequest(String email) {
    }

    public record PasswordResetRequest(String token, String password) {
    }

    public record CodeRequest(String code) {
    }
}
