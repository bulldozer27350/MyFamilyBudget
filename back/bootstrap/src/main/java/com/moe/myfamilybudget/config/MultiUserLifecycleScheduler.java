package com.moe.myfamilybudget.config;

import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.moe.myfamilybudget.application.port.EmailMessage;
import com.moe.myfamilybudget.application.port.EmailOutboxPort;
import com.moe.myfamilybudget.domain.identity.api.lifecycle.AccountLifecycleService;
import com.moe.myfamilybudget.domain.identity.api.lifecycle.AccountLifecycleService.InactivityAction;

/**
 * Tâches planifiées du cycle de vie multi-utilisateurs (EPIC-07, MAIL-005, OPS-002) :
 * <ul>
 *   <li>relève les rappels d'inactivité dus ({@code 4m}, {@code 8m}, {@code 23m}, {@code 24m}) et
 *       dépose les e-mails correspondants dans {@code mail_outbox} via {@link EmailOutboxPort} ;</li>
 *   <li>purge les Workspaces arrivés en fin de délai de grâce ({@code 7j}) ou d'inactivité RGPD.</li>
 * </ul>
 */
@Component
@ConditionalOnProperty(name = "myfamilybudget.deployment.mode", havingValue = "MULTI_USER")
public class MultiUserLifecycleScheduler {

    private static final Logger LOG = LoggerFactory.getLogger(MultiUserLifecycleScheduler.class);

    private final AccountLifecycleService lifecycleService;
    private final EmailOutboxPort emailOutboxPort;

    public MultiUserLifecycleScheduler(AccountLifecycleService lifecycleService,
                                       EmailOutboxPort emailOutboxPort) {
        this.lifecycleService = lifecycleService;
        this.emailOutboxPort = emailOutboxPort;
    }

    @Scheduled(cron = "${myfamilybudget.lifecycle.inactivity-cron:0 0 3 * * *}")
    public void runInactivityCheck() {
        List<InactivityAction> actions = lifecycleService.evaluateInactivity();
        for (InactivityAction action : actions) {
            String subject = switch (action.stage()) {
                case FINAL_WARNING_23M -> "MyFamilyBudget — Dernier avertissement avant suppression";
                case DELETION_TRIGGERED_24M -> "MyFamilyBudget — Suppression de votre compte planifiée (délai de 7 jours)";
                default -> "MyFamilyBudget — Votre compte est inactif";
            };
            String body = "Bonjour,\n\n"
                    + "Nous constatons une inactivité prolongée sur votre compte MyFamilyBudget ("
                    + action.stage().name() + ").\n"
                    + "Connectez-vous pour conserver vos données ou demandez la suppression de votre compte.\n";
            String idempotencyKey = "inactivity:" + action.userId() + ":" + action.stage().name();
            emailOutboxPort.enqueue(new EmailMessage(action.email().value(), subject, body, idempotencyKey));
        }
        LOG.info("Contrôle d'inactivité exécuté : {} action(s) mise(s) en file d'envoi.", actions.size());
    }

    @Scheduled(cron = "${myfamilybudget.lifecycle.purge-cron:0 30 3 * * *}")
    public void runExpiredWorkspacePurge() {
        List<UUID> purged = lifecycleService.purgeExpiredWorkspaces();
        LOG.info("Purge des Workspaces expirés exécutée : {} Workspace(s) purgé(s).", purged.size());
    }
}
