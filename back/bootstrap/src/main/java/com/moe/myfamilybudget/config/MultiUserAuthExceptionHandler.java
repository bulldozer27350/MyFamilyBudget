package com.moe.myfamilybudget.config;

import java.util.Map;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.fasterxml.jackson.databind.JsonMappingException;
import com.moe.myfamilybudget.application.snapshot.InvalidWorkspaceSnapshotException;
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
@RestControllerAdvice(assignableTypes = {MultiUserAuthController.class, MultiUserAccountController.class,
        MultiUserProfileController.class})
@Order(Ordered.HIGHEST_PRECEDENCE)
public class MultiUserAuthExceptionHandler {

    private static final Logger LOG = LoggerFactory.getLogger(MultiUserAuthExceptionHandler.class);

    @ExceptionHandler(EmailAlreadyInUseException.class)
    public ResponseEntity<Map<String, String>> handle(EmailAlreadyInUseException e) {
        LOG.debug("Inscription refusée, e-mail déjà utilisé.");
        return error(HttpStatus.CONFLICT, "EMAIL_ALREADY_IN_USE", e);
    }

    @ExceptionHandler(InvalidCredentialsException.class)
    public ResponseEntity<Map<String, String>> handle(InvalidCredentialsException e) {
        // Pas de détail (e-mail, raison) : voir LoginService, déjà consigné via SecurityAuditService
        // (SecurityEventType.LOGIN_FAILURE). Ce WARN sert uniquement de signal de volume pour un
        // futur tableau de bord (pic d'échecs = tentative de credential stuffing potentielle).
        LOG.warn("Tentative de connexion refusée : identifiants invalides.");
        return error(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", e);
    }

    @ExceptionHandler(MfaRequiredException.class)
    public ResponseEntity<Map<String, String>> handle(MfaRequiredException e) {
        LOG.debug("Connexion interrompue : second facteur requis.");
        return error(HttpStatus.UNAUTHORIZED, "MFA_REQUIRED", e);
    }

    @ExceptionHandler(AccountNotVerifiedException.class)
    public ResponseEntity<Map<String, String>> handle(AccountNotVerifiedException e) {
        LOG.debug("Connexion refusée : e-mail non vérifié.");
        return error(HttpStatus.FORBIDDEN, "EMAIL_NOT_VERIFIED", e);
    }

    @ExceptionHandler(TooManyLoginAttemptsException.class)
    public ResponseEntity<Map<String, String>> handle(TooManyLoginAttemptsException e) {
        // Déjà consigné via SecurityAuditService (SecurityEventType.LOGIN_THROTTLED) : ce WARN
        // reste le signal le plus direct d'une attaque par force brute en cours.
        LOG.warn("Connexion refusée : trop de tentatives, compte temporairement verrouillé.");
        return error(HttpStatus.TOO_MANY_REQUESTS, "TOO_MANY_ATTEMPTS", e);
    }

    @ExceptionHandler(WorkspaceAlreadyLockedException.class)
    public ResponseEntity<Map<String, String>> handle(WorkspaceAlreadyLockedException e) {
        LOG.warn("Connexion refusée : Workspace déjà verrouillé par une autre session active.");
        return error(HttpStatus.CONFLICT, "WORKSPACE_LOCKED", e);
    }

    @ExceptionHandler(InvalidOrExpiredTokenException.class)
    public ResponseEntity<Map<String, String>> handle(InvalidOrExpiredTokenException e) {
        // Vérification d'e-mail, réinitialisation de mot de passe ou invitation : un volume anormal
        // peut signaler une tentative de réutilisation ou de devinette de jeton.
        LOG.warn("Jeton invalide ou expiré refusé.");
        return error(HttpStatus.BAD_REQUEST, "INVALID_TOKEN", e);
    }

    @ExceptionHandler(WeakPasswordException.class)
    public ResponseEntity<Map<String, String>> handle(WeakPasswordException e) {
        LOG.debug("Mot de passe refusé : ne respecte pas la politique de robustesse.");
        return error(HttpStatus.BAD_REQUEST, "WEAK_PASSWORD", e);
    }

    @ExceptionHandler(InvalidWorkspaceSnapshotException.class)
    public ResponseEntity<Map<String, String>> handle(InvalidWorkspaceSnapshotException e) {
        // Les messages ne citent que des identifiants techniques, jamais de montants ni de libellés.
        LOG.warn("Import refusé : {} erreur(s) de cohérence. {}", e.getErrors().size(),
                e.getErrors().stream().limit(20).toList());
        return error(HttpStatus.BAD_REQUEST, "INVALID_SNAPSHOT", e);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, String>> handle(HttpMessageNotReadableException e) {
        // Jamais le message de Jackson : il recopie des valeurs du document reçu.
        String field = e.getCause() instanceof JsonMappingException mapping
                ? mapping.getPath().stream()
                        .map(r -> r.getFieldName() != null ? r.getFieldName() : "[" + r.getIndex() + "]")
                        .collect(Collectors.joining("."))
                : "inconnu";
        LOG.warn("Corps de requête illisible, champ : {}", field);
        return ResponseEntity.badRequest()
                .body(Map.of("code", "UNREADABLE_BODY", "message", "Format invalide, champ : " + field));
    }

    private static ResponseEntity<Map<String, String>> error(HttpStatus status, String code, RuntimeException e) {
        return ResponseEntity.status(status).body(Map.of("code", code, "message", e.getMessage()));
    }
}
