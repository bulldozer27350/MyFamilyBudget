package com.moe.myfamilybudget.config;

import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.moe.myfamilybudget.config.SessionAuthenticationFilter.AuthenticatedPrincipal;
import com.moe.myfamilybudget.domain.identity.api.EmailAddress;
import com.moe.myfamilybudget.domain.identity.api.IdentityUser;
import com.moe.myfamilybudget.domain.identity.api.IdentityUserRepositoryPort;
import com.moe.myfamilybudget.domain.identity.api.Workspace;
import com.moe.myfamilybudget.domain.identity.api.WorkspaceRepositoryPort;
import com.moe.myfamilybudget.domain.identity.api.WorkspaceStatus;
import com.moe.myfamilybudget.domain.identity.api.auth.PasswordHasherPort;
import com.moe.myfamilybudget.domain.identity.api.invitation.InvalidInvitationException;
import com.moe.myfamilybudget.domain.identity.api.invitation.InvitationEmailMismatchException;
import com.moe.myfamilybudget.domain.identity.api.invitation.InvitationLimitExceededException;
import com.moe.myfamilybudget.domain.identity.api.invitation.WorkspaceInvitation;
import com.moe.myfamilybudget.domain.identity.api.invitation.WorkspaceInvitationService;
import com.moe.myfamilybudget.domain.identity.api.lifecycle.AccountLifecycleService;
import com.moe.myfamilybudget.domain.identity.core.auth.AccountRecoveryService;
import com.moe.myfamilybudget.domain.identity.core.auth.MfaService;
import com.moe.myfamilybudget.domain.identity.core.auth.PasswordPolicyValidator;
import com.moe.myfamilybudget.domain.identity.core.auth.SessionService;
import com.moe.myfamilybudget.domain.identity.core.lifecycle.LifecycleStorePort;

/**
 * Gestion du compte connecté ({@code MULTI_USER}) : profil, mot de passe, invitations et suppression.
 * Les erreurs de saisie répondent 400 et jamais 401, qui renverrait le front vers la connexion.
 */
@RestController
@ConditionalOnProperty(name = "myfamilybudget.deployment.mode", havingValue = "MULTI_USER")
public class MultiUserProfileController {

    private final IdentityUserRepositoryPort users;
    private final WorkspaceRepositoryPort workspaces;
    private final LifecycleStorePort lifecycleStore;
    private final PasswordHasherPort passwordHasher;
    private final SessionService sessionService;
    private final MfaService mfaService;
    private final WorkspaceInvitationService invitations;
    private final AccountLifecycleService lifecycleService;
    private final AccountRecoveryService recoveryService;
    private final AccountMailer mailer;
    private final Clock clock;
    private final boolean cookieSecure;

    public MultiUserProfileController(IdentityUserRepositoryPort users,
                                      WorkspaceRepositoryPort workspaces,
                                      LifecycleStorePort lifecycleStore,
                                      PasswordHasherPort passwordHasher,
                                      SessionService sessionService,
                                      MfaService mfaService,
                                      WorkspaceInvitationService invitations,
                                      AccountLifecycleService lifecycleService,
                                      AccountRecoveryService recoveryService,
                                      AccountMailer mailer,
                                      Clock identityClock,
                                      @Value("${myfamilybudget.security.cookie-secure:true}") boolean cookieSecure) {
        this.users = users;
        this.workspaces = workspaces;
        this.lifecycleStore = lifecycleStore;
        this.passwordHasher = passwordHasher;
        this.sessionService = sessionService;
        this.mfaService = mfaService;
        this.invitations = invitations;
        this.lifecycleService = lifecycleService;
        this.recoveryService = recoveryService;
        this.mailer = mailer;
        this.clock = identityClock;
        this.cookieSecure = cookieSecure;
    }

    @GetMapping("/my-account")
    public Map<String, Object> profile(@AuthenticationPrincipal AuthenticatedPrincipal principal) {
        IdentityUser user = user(principal);
        Workspace workspace = workspaces.findById(principal.workspaceId()).orElseThrow();
        Instant deletionAt = lifecycleStore.findWorkspace(principal.workspaceId())
                .filter(w -> w.status() == WorkspaceStatus.PENDING_DELETION)
                .map(LifecycleStorePort.WorkspaceLifecycleState::scheduledDeletionAt)
                .orElse(null);
        Map<String, Object> body = new HashMap<>();
        body.put("email", user.email().value());
        body.put("workspaceName", workspace.name());
        body.put("mfaEnabled", mfaService.isEnabled(user.id()));
        body.put("deletionScheduledAt", deletionAt == null ? null : deletionAt.toString());
        return body;
    }

    @PutMapping("/my-account/workspace")
    public ResponseEntity<Void> renameWorkspace(@AuthenticationPrincipal AuthenticatedPrincipal principal,
                                                @RequestBody NameRequest request) {
        if (request.name() == null || request.name().isBlank() || request.name().strip().length() > 100) {
            throw new IllegalArgumentException("Le nom de la famille doit compter de 1 à 100 caractères.");
        }
        Workspace current = workspaces.findById(principal.workspaceId()).orElseThrow();
        workspaces.save(new Workspace(current.id(), request.name().strip(), current.status(),
                current.createdAt(), clock.instant()));
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/my-account/password")
    public ResponseEntity<Void> changePassword(@AuthenticationPrincipal AuthenticatedPrincipal principal,
                                               @RequestBody PasswordChangeRequest request) {
        IdentityUser user = user(principal);
        requirePassword(user, request.currentPassword());
        PasswordPolicyValidator.validate(request.newPassword());
        users.save(new IdentityUser(user.id(), user.email(), user.emailVerified(),
                passwordHasher.hash(request.newPassword()), user.createdAt(), user.lastAuthenticatedAt()));
        sessionService.revokeAllOtherSessions(user.id(), principal.sessionId());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/my-account/invitations")
    public List<InvitationView> listInvitations(@AuthenticationPrincipal AuthenticatedPrincipal principal) {
        return invitations.listInvitations(principal.workspaceId()).stream().map(InvitationView::of).toList();
    }

    @PostMapping("/my-account/invitations")
    public ResponseEntity<InvitationView> invite(@AuthenticationPrincipal AuthenticatedPrincipal principal,
                                                 @RequestBody InviteRequest request) {
        if (request.email() == null) {
            throw new IllegalArgumentException("L'adresse e-mail est obligatoire.");
        }
        var created = invitations.createInvitation(
                principal.workspaceId(), principal.userId(), new EmailAddress(request.email()));
        mailer.sendInvitation(created.invitation().email().value(), created.rawToken());
        return ResponseEntity.status(HttpStatus.CREATED).body(InvitationView.of(created.invitation()));
    }

    @DeleteMapping("/my-account/invitations/{id}")
    public ResponseEntity<Void> revokeInvitation(@AuthenticationPrincipal AuthenticatedPrincipal principal,
                                                 @PathVariable("id") UUID id) {
        invitations.revokeInvitation(principal.workspaceId(), principal.userId(), id);
        return ResponseEntity.noContent().build();
    }

    /** Création de compte par un invité (route publique, déjà autorisée par {@link SecurityConfig}). */
    @PostMapping("/invitations/accept")
    public ResponseEntity<Void> acceptInvitation(@RequestBody AcceptRequest request) {
        if (request.email() == null) {
            throw new IllegalArgumentException("L'adresse e-mail est obligatoire.");
        }
        PasswordPolicyValidator.validate(request.password());
        var accepted = invitations.acceptInvitation(
                request.token(), new EmailAddress(request.email()), passwordHasher.hash(request.password()));
        mailer.sendEmailVerification(accepted.user().email().value(),
                recoveryService.issueEmailVerification(accepted.user().id()));
        return ResponseEntity.status(HttpStatus.CREATED).build();
    }

    @PostMapping("/my-account/delete")
    public ResponseEntity<Map<String, Object>> deleteAccount(@AuthenticationPrincipal AuthenticatedPrincipal principal,
                                                             @RequestBody DeleteRequest request) {
        IdentityUser user = user(principal);
        requirePassword(user, request.password());
        if (mfaService.isEnabled(user.id()) && !mfaService.verifySecondFactor(user.id(), request.mfaCode())) {
            throw new IllegalArgumentException("Code de double authentification invalide.");
        }
        var result = lifecycleService.deleteAccountOrLeaveWorkspace(user.id(), principal.workspaceId());
        Map<String, Object> body = new HashMap<>();
        body.put("accountDeleted", result.accountDeleted());
        body.put("deletionScheduledAt",
                result.scheduledDeletionAt() == null ? null : result.scheduledDeletionAt().toString());
        ResponseEntity.BodyBuilder response = ResponseEntity.ok();
        if (result.accountDeleted()) {
            response.header(HttpHeaders.SET_COOKIE, ResponseCookie
                    .from(SessionAuthenticationFilter.SESSION_COOKIE_NAME, "")
                    .httpOnly(true).secure(cookieSecure).sameSite("Lax").path("/").maxAge(0)
                    .build().toString());
        }
        return response.body(body);
    }

    @PostMapping("/my-account/deletion/cancel")
    public ResponseEntity<Void> cancelDeletion(@AuthenticationPrincipal AuthenticatedPrincipal principal) {
        lifecycleService.cancelWorkspaceDeletion(principal.workspaceId(), principal.userId());
        return ResponseEntity.noContent().build();
    }

    @ExceptionHandler({IllegalArgumentException.class, InvalidInvitationException.class,
            InvitationEmailMismatchException.class})
    public ResponseEntity<Map<String, String>> badRequest(RuntimeException e) {
        return ResponseEntity.badRequest().body(Map.of("code", "INVALID_REQUEST", "message", e.getMessage()));
    }

    @ExceptionHandler(InvitationLimitExceededException.class)
    public ResponseEntity<Map<String, String>> tooMany(InvitationLimitExceededException e) {
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .body(Map.of("code", "INVITATION_LIMIT", "message", e.getMessage()));
    }

    private IdentityUser user(AuthenticatedPrincipal principal) {
        return users.findById(principal.userId()).orElseThrow();
    }

    private void requirePassword(IdentityUser user, String password) {
        if (password == null || !passwordHasher.matches(password, user.passwordHash())) {
            throw new IllegalArgumentException("Mot de passe actuel incorrect.");
        }
    }

    public record InvitationView(UUID id, String email, String status, String createdAt, String expiresAt) {
        static InvitationView of(WorkspaceInvitation i) {
            return new InvitationView(i.id(), i.email().value(), i.status().name(),
                    i.createdAt().toString(), i.expiresAt().toString());
        }
    }

    public record NameRequest(String name) {
    }

    public record PasswordChangeRequest(String currentPassword, String newPassword) {
    }

    public record InviteRequest(String email) {
    }

    public record AcceptRequest(String token, String email, String password) {
    }

    public record DeleteRequest(String password, String mfaCode) {
    }
}
