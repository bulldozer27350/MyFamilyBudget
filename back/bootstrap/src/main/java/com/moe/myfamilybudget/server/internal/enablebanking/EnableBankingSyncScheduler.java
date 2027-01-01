package com.moe.myfamilybudget.server.internal.enablebanking;

import com.moe.myfamilybudget.config.DeploymentMode;
import com.moe.myfamilybudget.config.DeploymentProperties;
import com.moe.myfamilybudget.domain.bankpointage.calculation.EnableBankingSyncService;
import com.moe.myfamilybudget.infra.jpa.workspace.WorkspaceContext;
import com.moe.myfamilybudget.domain.bankpointage.calculation.EnableBankingSyncSettingsService;
import com.moe.myfamilybudget.domain.bankpointage.model.EnableBankingConsentExpiredException;
import com.moe.myfamilybudget.domain.bankpointage.model.EnableBankingException;
import com.moe.myfamilybudget.domain.bankpointage.model.EnableBankingSyncResult;
import com.moe.myfamilybudget.domain.bankpointage.model.EnableBankingSyncSettings;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

/**
 * Planificateur de synchronisation Enable Banking (EB-07 & EB-08) :
 * <ul>
 *   <li>déclenchement unique au lancement de l'application ({@link ApplicationReadyEvent}) si activé ;</li>
 *   <li>déclenchement périodique selon l'intervalle en heures configuré dans les réglages ;</li>
 *   <li>publication d'alerte avant expiration du consentement DSP2 (90 jours) ou en cas d'expiration.</li>
 * </ul>
 */
@Component
@EnableScheduling
@ConditionalOnProperty(name = "myfamilybudget.enable-banking.scheduler-enabled", havingValue = "true", matchIfMissing = true)
public class EnableBankingSyncScheduler {

    private static final Logger log = LoggerFactory.getLogger(EnableBankingSyncScheduler.class);
    private static final long EXPIRING_SOON_DAYS = 7;

    private final EnableBankingSyncService syncService;
    private final EnableBankingSyncSettingsService syncSettingsService;
    private final ApplicationEventPublisher eventPublisher;
    private final DeploymentProperties deploymentProperties;

    private volatile Instant lastPeriodicRun;
    private volatile Instant lastConsentAlertAt;

    public EnableBankingSyncScheduler(
            EnableBankingSyncService syncService,
            EnableBankingSyncSettingsService syncSettingsService,
            ApplicationEventPublisher eventPublisher,
            DeploymentProperties deploymentProperties) {
        this.syncService = syncService;
        this.syncSettingsService = syncSettingsService;
        this.eventPublisher = eventPublisher;
        this.deploymentProperties = deploymentProperties;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onApplicationReady() {
        runInSingleUserWorkspace(() -> {
            EnableBankingSyncSettings settings = syncSettingsService.getSettings();
            if (!settings.syncOnStartup()) {
                return;
            }
            if (!syncService.isConfigured()) {
                log.debug("Synchronisation Enable Banking au lancement ignorée : {}", syncService.unavailableReason());
                return;
            }
            log.info("Synchronisation Enable Banking au lancement déclenchée.");
            executeSync();
        });
    }

    @Scheduled(
            initialDelayString = "${myfamilybudget.enable-banking.refresh.initial-delay:PT1M}",
            fixedDelayString = "${myfamilybudget.enable-banking.refresh.check-interval:PT1M}")
    public void refresh() {
        runInSingleUserWorkspace(() -> {
            EnableBankingSyncSettings settings = syncSettingsService.getSettings();
            if (!settings.periodicSyncEnabled()) {
                return;
            }
            if (!syncService.isConfigured()) {
                log.debug("Synchronisation Enable Banking planifiée ignorée : {}", syncService.unavailableReason());
                return;
            }

            Instant now = Instant.now();
            long requiredMinutes = Math.max(1, settings.periodicSyncIntervalHours()) * 60L;
            if (lastPeriodicRun != null && Duration.between(lastPeriodicRun, now).toMinutes() < requiredMinutes) {
                return;
            }

            lastPeriodicRun = now;
            executeSync();
        });
    }

    private void runInSingleUserWorkspace(Runnable action) {
        if (deploymentProperties != null && deploymentProperties.getMode() == DeploymentMode.MULTI_USER) {
            return;
        }
        WorkspaceContext.runInWorkspace(WorkspaceContext.SINGLE_USER_WORKSPACE_ID, action);
    }

    private void executeSync() {
        checkConsentExpiration(syncSettingsService.getSettings());
        try {
            EnableBankingSyncResult result = syncService.sync();
            boolean consentExpired = result.accounts().stream()
                    .anyMatch(a -> a.error() != null && a.error().contains("expiré"));
            if (consentExpired) {
                notifyConsentIssue(
                        "Connexion bancaire expirée",
                        "Votre autorisation bancaire Enable Banking (90 jours) a expiré. "
                                + "Reconnectez votre banque dans les Réglages.");
            }
        } catch (EnableBankingConsentExpiredException e) {
            log.warn("Consentement Enable Banking expiré : {}", e.getMessage());
            notifyConsentIssue("Connexion bancaire expirée", e.getMessage());
        } catch (EnableBankingException e) {
            log.error("Échec de la synchronisation Enable Banking planifiée : {}", e.getMessage(), e);
        }
    }

    private void checkConsentExpiration(EnableBankingSyncSettings settings) {
        Instant expiresAt = settings.consentExpiresAt();
        if (expiresAt == null) {
            return;
        }
        long daysRemaining = ChronoUnit.DAYS.between(Instant.now(), expiresAt);
        if (daysRemaining <= EXPIRING_SOON_DAYS) {
            String message = daysRemaining <= 0
                    ? "Votre autorisation bancaire Enable Banking a expiré. Reconnectez votre banque dans les Réglages."
                    : "Votre autorisation bancaire Enable Banking expire dans " + daysRemaining
                            + " jour(s). Pensez à la renouveler dans les Réglages.";
            notifyConsentIssue("Renouvellement de connexion bancaire", message);
        }
    }

    private void notifyConsentIssue(String title, String body) {
        Instant now = Instant.now();
        if (lastConsentAlertAt != null && Duration.between(lastConsentAlertAt, now).toHours() < 24) {
            return;
        }
        lastConsentAlertAt = now;
        eventPublisher.publishEvent(new EnableBankingConsentAlertEvent(title, body));
    }
}
