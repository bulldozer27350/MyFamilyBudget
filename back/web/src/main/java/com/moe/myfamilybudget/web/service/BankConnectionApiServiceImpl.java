package com.moe.myfamilybudget.web.service;

import com.moe.myfamilybudget.api.controller.ConnexionBancaireApi;
import com.moe.myfamilybudget.domain.bankconnection.model.ApplicationRegistrationRequest;
import com.moe.myfamilybudget.domain.bankconnection.model.AspspSummary;
import com.moe.myfamilybudget.domain.bankconnection.model.BankConnectionException;
import com.moe.myfamilybudget.domain.bankconnection.model.BankConsentResult;
import com.moe.myfamilybudget.domain.bankconnection.model.ConnectedAccount;
import com.moe.myfamilybudget.domain.bankconnection.model.LastAspspSelection;
import com.moe.myfamilybudget.domain.bankconnection.model.OnboardingStatus;
import com.moe.myfamilybudget.domain.bankconnection.service.BankConsentService;
import com.moe.myfamilybudget.domain.bankconnection.service.BankOnboardingService;
import com.moe.myfamilybudget.domain.bankpointage.calculation.EnableBankingSyncService;
import com.moe.myfamilybudget.domain.bankpointage.calculation.EnableBankingSyncSettingsService;
import com.moe.myfamilybudget.domain.bankpointage.model.EnableBankingAccountMatchStatus;
import com.moe.myfamilybudget.domain.bankpointage.model.EnableBankingException;
import com.moe.myfamilybudget.domain.bankpointage.model.EnableBankingSyncSettings;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.springframework.http.HttpHeaders;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Contrôleur REST de la connexion bancaire Enable Banking (onboarding, choix de
 * la banque, consentement DSP2 et réglages de synchronisation automatique).
 */
@Service
@RestController
public class BankConnectionApiServiceImpl implements ConnexionBancaireApi {

    private static final Logger log = LoggerFactory.getLogger(BankConnectionApiServiceImpl.class);
    private static final long EXPIRING_SOON_DAYS = 7;
    private static final long CONSENT_TOTAL_DAYS = 90;

    private final BankOnboardingService onboardingService;
    private final BankConsentService consentService;
    private final EnableBankingSyncService syncService;
    private final EnableBankingSyncSettingsService syncSettingsService;
    private final EnableBankingRuntimePort runtimePort;
    private final String redirectUrl;
    private final String cpCallbackUrl;
    private final String settingsBaseUrl;
    private final Path onboardingDir;

    public BankConnectionApiServiceImpl(
            BankOnboardingService onboardingService,
            BankConsentService consentService,
            EnableBankingSyncService syncService,
            EnableBankingSyncSettingsService syncSettingsService,
            EnableBankingRuntimePort runtimePort,
            @Value("${myfamilybudget.enable-banking.redirect-url:https://localhost:8443/api/v1/bank-connection/consent/callback}") String redirectUrl,
            @Value("${myfamilybudget.enable-banking.cp-callback-url:http://localhost:8080/api/v1/bank-connection/onboarding/cp-callback}") String cpCallbackUrl,
            @Value("${server.port:8080}") int serverPort,
            @Value("${myfamilybudget.enable-banking.onboarding-dir:}") String onboardingDir) {
        this.onboardingService = onboardingService;
        this.consentService = consentService;
        this.syncService = syncService;
        this.syncSettingsService = syncSettingsService;
        this.runtimePort = runtimePort;
        this.redirectUrl = redirectUrl;
        this.cpCallbackUrl = cpCallbackUrl;
        this.settingsBaseUrl = "http://localhost:" + serverPort + "/api/v1/settings.html";
        this.onboardingDir = (onboardingDir != null && !onboardingDir.isBlank())
                ? Path.of(onboardingDir.trim())
                : Path.of(System.getProperty("user.home"), ".myfamilybudget", "enable-banking");
    }

    @Override
    public ResponseEntity<Object> getBankConnectionStatus() {
        OnboardingStatus onboarding = onboardingService.getStatus();
        List<ConnectedAccount> accounts = consentService.getConnectedAccounts();
        EnableBankingSyncSettings syncSettings = syncSettingsService.getSettings();

        Instant expiresAt = syncSettings.consentExpiresAt();
        Long daysRemaining = expiresAt != null
                ? Math.max(0L, ChronoUnit.DAYS.between(Instant.now(), expiresAt))
                : null;
        boolean expiringSoon = daysRemaining != null && daysRemaining <= EXPIRING_SOON_DAYS;
        boolean expired = expiresAt != null && expiresAt.isBefore(Instant.now());

        // CPT-07, reste à faire (back/doc/architecture/35-backlog-comptes-courants-multiples.md) : indexé
        // par libellé, même source que accounts ci-dessus (tous deux dérivés du même résultat de
        // consentement, voir LocalEnableBankingRuntimeAdapter#applyConsentResult, dépôt MyFamilyBudget).
        Map<String, EnableBankingAccountMatchStatus> matchByLabel = syncService.matchStatus().stream()
                .collect(Collectors.toMap(EnableBankingAccountMatchStatus::label, m -> m, (first, second) -> first));

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("signedIn", onboarding.signedIn());
        body.put("hasApplication", onboarding.hasApplication());
        body.put("email", onboarding.email());
        body.put("connected", syncService.isConfigured());
        body.put("syncConfigured", syncService.isConfigured());
        body.put("unavailableReason", syncService.isConfigured() ? null : syncService.unavailableReason());
        // Ne jamais exposer les UID techniques à l'IHM : uniquement les libellés, plus l'état d'appariement
        // avec un compte interne (CPT-07) pour permettre l'association depuis les Paramètres si absent.
        body.put("accounts", accounts.stream().map(a -> {
            EnableBankingAccountMatchStatus match = matchByLabel.get(a.label());
            Map<String, Object> accountMap = new LinkedHashMap<>();
            accountMap.put("label", a.label());
            accountMap.put("matched", match != null && match.matched());
            accountMap.put("accountId", match != null ? match.accountId() : null);
            accountMap.put("accountLabel", match != null ? match.accountLabel() : null);
            return accountMap;
        }).toList());
        body.put("consentExpiresAt", expiresAt != null ? expiresAt.toString() : null);
        body.put("consentDaysRemaining", daysRemaining);
        body.put("consentTotalDays", CONSENT_TOTAL_DAYS);
        body.put("consentExpiringSoon", expiringSoon);
        body.put("consentExpired", expired);
        // EB-09 : dernière banque connue (voir BankConsentService#getLastAspsp), pour que l'IHM puisse
        // proposer un renouvellement en un clic sans faire reparcourir la sélection du pays puis de la
        // banque dans la liste Enable Banking.
        Optional<LastAspspSelection> lastAspsp = consentService.getLastAspsp();
        body.put("lastAspspName", lastAspsp.map(LastAspspSelection::aspspName).orElse(null));
        body.put("lastAspspCountry", lastAspsp.map(LastAspspSelection::aspspCountry).orElse(null));
        return ResponseEntity.ok(body);
    }

    /**
     * CPT-07, reste à faire (back/doc/architecture/35-backlog-comptes-courants-multiples.md) : associe un
     * compte Enable Banking (par son libellé, tel qu'affiché par {@link #getBankConnectionStatus()}) à un
     * compte interne déjà créé — depuis la vue Import (3.1 du document 35), seul endroit où un compte se
     * crée. Ce contrôleur ne crée jamais de compte lui-même.
     */
    @Override
    @SuppressWarnings("unchecked")
    public ResponseEntity<Object> linkBankConnectionAccount(Object requestBody) {
        Map<String, Object> body = requestBody instanceof Map<?, ?> m ? (Map<String, Object>) m : Map.of();
        String label = body.get("label") != null ? String.valueOf(body.get("label")).trim() : "";
        String accountId = body.get("accountId") != null ? String.valueOf(body.get("accountId")).trim() : "";
        if (label.isEmpty() || accountId.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("error", "label et accountId sont obligatoires."));
        }
        try {
            syncService.linkAccount(label, accountId);
            return ResponseEntity.ok(Map.of("status", "linked"));
        } catch (IllegalArgumentException | UnsupportedOperationException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    @Override
    @SuppressWarnings("unchecked")
    public ResponseEntity<Object> startBankConnectionSignIn(Object requestBody) {
        Map<String, Object> body = requestBody instanceof Map<?, ?> m ? (Map<String, Object>) m : Map.of();
        String email = body.get("email") != null ? String.valueOf(body.get("email")).trim() : "";
        if (email.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("error", "L'adresse email est obligatoire."));
        }
        try {
            onboardingService.startEmailSignIn(email, cpCallbackUrl);
            return ResponseEntity.ok(Map.of("status", "email_sent"));
        } catch (BankConnectionException | IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(Map.of("error", e.getMessage()));
        }
    }

    @Override
    public ResponseEntity<String> handleBankConnectionCpCallback(String oobCode) {
        if (oobCode == null || oobCode.isBlank()) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .contentType(MediaType.TEXT_HTML)
                    .body(renderPage("Lien invalide", "Aucun paramètre 'oobCode' reçu dans l'URL de retour."));
        }
        try {
            onboardingService.completeEmailSignIn(oobCode);
            return ResponseEntity.ok()
                    .contentType(MediaType.TEXT_HTML)
                    .body(renderRedirectPage(
                            "Connexion réussie",
                            "Votre adresse email est vérifiée. Redirection vers MyFamilyBudget dans 2 secondes…",
                            settingsBaseUrl + "?tab=bankConnection"));
        } catch (RuntimeException e) {
            return ResponseEntity.ok()
                    .contentType(MediaType.TEXT_HTML)
                    .body(renderPage("Échec de la connexion", String.valueOf(e.getMessage())));
        }
    }

    @Override
    public synchronized ResponseEntity<Object> registerBankConnectionApplication() {
        try {
            OnboardingStatus status = onboardingService.getStatus();
            if (status.hasApplication() && status.applicationId() != null) {
                return ResponseEntity.ok(Map.of("applicationId", status.applicationId()));
            }
            String appId = onboardingService.registerApplication(new ApplicationRegistrationRequest(
                    "MyFamilyBudget - usage personnel",
                    List.of(redirectUrl),
                    "Application personnelle MyFamilyBudget",
                    status.email(),
                    legalUrl("/api/v1/bank-connection/legal/privacy"),
                    legalUrl("/api/v1/bank-connection/legal/terms")));
            return ResponseEntity.ok(Map.of("applicationId", appId));
        } catch (BankConnectionException e) {
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(Map.of("error", e.getMessage()));
        } catch (IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.PRECONDITION_FAILED).body(Map.of("error", e.getMessage()));
        }
    }

    @Override
    public ResponseEntity<Object> listBankConnectionBanks(String country) {
        try {
            List<AspspSummary> banks = consentService.listBanks(country);
            return ResponseEntity.ok(Map.of("banks", banks));
        } catch (BankConnectionException | IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(Map.of("error", e.getMessage()));
        }
    }

    @Override
    @SuppressWarnings("unchecked")
    public ResponseEntity<Object> startBankConnectionConsent(Object requestBody) {
        Map<String, Object> body = requestBody instanceof Map<?, ?> m ? (Map<String, Object>) m : Map.of();
        String aspspName = body.get("aspspName") != null ? String.valueOf(body.get("aspspName")).trim() : "";
        String aspspCountry = body.get("aspspCountry") != null
                ? String.valueOf(body.get("aspspCountry")).trim()
                : "";
        if (aspspName.isEmpty()) {
            // EB-09, renouvellement en un clic (bouton "Renouveler le consentement" de la section
            // Settings) : aucune banque transmise, on reprend la dernière avec laquelle un consentement
            // a réussi, sans faire reparcourir à l'utilisateur la sélection du pays puis de la banque.
            Optional<LastAspspSelection> lastAspsp = consentService.getLastAspsp();
            if (lastAspsp.isEmpty()) {
                return ResponseEntity.badRequest().body(Map.of(
                        "error",
                        "Le nom de la banque est obligatoire : aucune connexion précédente à reprendre."));
            }
            aspspName = lastAspsp.get().aspspName();
            aspspCountry = lastAspsp.get().aspspCountry();
        } else if (aspspCountry.isEmpty()) {
            aspspCountry = "FR";
        }
        try {
            String url = consentService.startAuthorization(aspspName, aspspCountry, redirectUrl);
            return ResponseEntity.ok(Map.of("url", url));
        } catch (BankConnectionException | IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(Map.of("error", e.getMessage()));
        }
    }

    @Override
    public ResponseEntity<String> handleBankConnectionConsentCallback(
            String code, String state, String error, String errorDescription) {
        if (error != null) {
            return ResponseEntity.ok()
                    .contentType(MediaType.TEXT_HTML)
                    .body(renderPage("Consentement refusé ou annulé",
                            "Erreur renvoyée par la banque : " + error
                                    + (errorDescription != null ? " — " + errorDescription : "")));
        }
        if (code == null || code.isBlank()) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .contentType(MediaType.TEXT_HTML)
                    .body(renderPage("Callback invalide", "Aucun paramètre 'code' reçu dans l'URL de retour."));
        }

        try {
            BankConsentResult result = consentService.completeAuthorization(code, state);
            runtimePort.applyConsentResult(result);

            String syncNote;
            try {
                syncService.sync();
                syncNote = "La première synchronisation de vos transactions a été effectuée.";
            } catch (EnableBankingException e) {
                log.warn("Connexion réussie mais première synchronisation en erreur : {}", e.getMessage());
                syncNote = "La connexion est active, mais la première synchronisation a rencontré une erreur : "
                        + e.getMessage();
            }

            return ResponseEntity.ok()
                    .contentType(MediaType.TEXT_HTML)
                    .body(renderRedirectPage(
                            "Banque connectée",
                            "Votre banque (" + result.bankName() + ") est maintenant connectée à MyFamilyBudget. "
                                    + syncNote + " Redirection vers MyFamilyBudget dans 2 secondes…",
                            settingsBaseUrl + "?tab=bankConnection&bankConnected=true"));
        } catch (BankConnectionException e) {
            return ResponseEntity.ok()
                    .contentType(MediaType.TEXT_HTML)
                    .body(renderPage("Échec de la connexion bancaire", e.getMessage()));
        }
    }

    @Override
    public ResponseEntity<String> getBankConnectionPrivacyPolicy() {
        return ResponseEntity.ok()
                .contentType(MediaType.TEXT_HTML)
                .body(renderPage("Politique de confidentialité",
                        "Application personnelle et non commerciale, utilisée uniquement par son propriétaire "
                                + "pour connecter son propre compte bancaire via Enable Banking depuis MyFamilyBudget. "
                                + "Aucune donnée n'est transmise à un tiers autre qu'Enable Banking lui-même."));
    }

    @Override
    public ResponseEntity<String> getBankConnectionTerms() {
        return ResponseEntity.ok()
                .contentType(MediaType.TEXT_HTML)
                .body(renderPage("Conditions d'utilisation",
                        "Application personnelle et non commerciale. Son utilisation se limite à la connexion, "
                                + "par son propriétaire, de son propre compte bancaire via Enable Banking."));
    }

    @Override
    public ResponseEntity<Object> getBankConnectionSyncSettings() {
        return ResponseEntity.ok(toSyncSettingsMap(syncSettingsService.getSettings()));
    }

    @Override
    @SuppressWarnings("unchecked")
    public ResponseEntity<Object> updateBankConnectionSyncSettings(Object requestBody) {
        Map<String, Object> body = requestBody instanceof Map<?, ?> m ? (Map<String, Object>) m : Map.of();
        boolean syncOnStartup = Boolean.TRUE.equals(body.get("syncOnStartup"));
        boolean periodicSyncEnabled = !Boolean.FALSE.equals(body.get("periodicSyncEnabled"));
        int intervalHours = EnableBankingSyncSettings.DEFAULT_INTERVAL_HOURS;
        Object rawInterval = body.get("periodicSyncIntervalHours");
        if (rawInterval instanceof Number num) {
            intervalHours = num.intValue();
        }
        try {
            EnableBankingSyncSettings updated = syncSettingsService.updateSchedule(
                    syncOnStartup, periodicSyncEnabled, intervalHours);
            return ResponseEntity.ok(toSyncSettingsMap(updated));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    @Override
    public ResponseEntity<Object> resetBankConnection() {
        try {
            Files.deleteIfExists(onboardingDir.resolve("cp-auth.json"));
            Files.deleteIfExists(onboardingDir.resolve("application.json"));
            Files.deleteIfExists(onboardingDir.resolve("application-key.pem"));
            Files.deleteIfExists(onboardingDir.resolve("accounts.json"));
            return ResponseEntity.ok(Map.of("status", "reset"));
        } catch (IOException e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", "Impossible de réinitialiser les fichiers locaux : " + e.getMessage()));
        }
    }

    private Map<String, Object> toSyncSettingsMap(EnableBankingSyncSettings settings) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("syncOnStartup", settings.syncOnStartup());
        map.put("periodicSyncEnabled", settings.periodicSyncEnabled());
        map.put("periodicSyncIntervalHours", settings.periodicSyncIntervalHours());
        return map;
    }

    private String legalUrl(String path) {
        try {
            URI redirectUri = new URI(redirectUrl);
            return new URI(redirectUri.getScheme(), null, redirectUri.getHost(), redirectUri.getPort(), path, null, null)
                    .toString();
        } catch (URISyntaxException e) {
            throw new IllegalStateException("redirect-url invalide : " + redirectUrl, e);
        }
    }

    private static String renderPage(String title, String body) {
        return "<!DOCTYPE html><html lang=\"fr\"><head><meta charset=\"UTF-8\">"
                + "<title>" + escapeHtml(title) + "</title>"
                + "<style>body{font-family:sans-serif;max-width:700px;margin:60px auto;padding:0 16px;line-height:1.5;}</style>"
                + "</head><body><h1>" + escapeHtml(title) + "</h1>"
                + "<p>" + escapeHtml(body) + "</p></body></html>";
    }

    private static String renderRedirectPage(String title, String body, String targetUrl) {
        String safeUrl = escapeHtml(targetUrl);
        return "<!DOCTYPE html><html lang=\"fr\"><head><meta charset=\"UTF-8\">"
                + "<meta http-equiv=\"refresh\" content=\"2;url=" + safeUrl + "\">"
                + "<title>" + escapeHtml(title) + "</title>"
                + "<style>body{font-family:sans-serif;max-width:700px;margin:60px auto;padding:0 16px;line-height:1.5;}</style>"
                + "</head><body><h1>" + escapeHtml(title) + "</h1>"
                + "<p>" + escapeHtml(body) + "</p>"
                + "<p><a href=\"" + safeUrl + "\">Retourner immédiatement à MyFamilyBudget</a></p>"
                + "<script>setTimeout(function(){ window.location.href = " + jsString(targetUrl) + "; }, 2000);</script>"
                + "</body></html>";
    }

    private static String jsString(String value) {
        return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    private static String escapeHtml(String value) {
        return value == null ? "" : value
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;");
    }
}
