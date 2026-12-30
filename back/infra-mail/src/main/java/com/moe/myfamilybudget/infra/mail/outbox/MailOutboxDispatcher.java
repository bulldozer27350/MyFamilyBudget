package com.moe.myfamilybudget.infra.mail.outbox;

import com.moe.myfamilybudget.application.port.EmailMessage;
import com.moe.myfamilybudget.application.port.EmailSenderPort;
import com.moe.myfamilybudget.infra.mail.MailProperties;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Dépile les e-mails en attente hors de toute transaction métier, avec backoff
 * exponentiel borné à 6 heures (MAIL-005).
 */
@Component
public class MailOutboxDispatcher {

    private static final Logger LOGGER = LoggerFactory.getLogger(MailOutboxDispatcher.class);
    private static final Duration MAX_RETRY_DELAY = Duration.ofHours(6);

    private final MailOutboxRepository repository;
    private final EmailSenderPort sender;
    private final MailProperties properties;
    private final Clock clock;

    @Autowired
    public MailOutboxDispatcher(
            MailOutboxRepository repository,
            EmailSenderPort sender,
            MailProperties properties) {
        this(repository, sender, properties, Clock.systemUTC());
    }

    public MailOutboxDispatcher(
            MailOutboxRepository repository,
            EmailSenderPort sender,
            MailProperties properties,
            Clock clock) {
        this.repository = repository;
        this.sender = sender;
        this.properties = properties;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${myfamilybudget.mail.dispatch-interval:PT30S}")
    public int dispatchPending() {
        if (!properties.isEnabled()) {
            return 0;
        }
        Instant now = clock.instant();
        List<MailOutboxEntity> due = repository
                .findTop20ByStatusAndNextAttemptAtLessThanEqualOrderByNextAttemptAtAsc(
                        MailOutboxStatus.PENDING, now);
        int sentCount = 0;
        for (MailOutboxEntity entity : due) {
            if (attemptSend(entity, now)) {
                sentCount++;
            }
        }
        return sentCount;
    }

    private boolean attemptSend(MailOutboxEntity entity, Instant now) {
        int attempt = entity.getAttempts() + 1;
        entity.setAttempts(attempt);
        try {
            sender.send(new EmailMessage(
                    entity.getRecipient(),
                    entity.getSubject(),
                    entity.getBodyText(),
                    entity.getIdempotencyKey()));
            entity.setStatus(MailOutboxStatus.SENT);
            entity.setSentAt(now);
            entity.setLastError(null);
            repository.save(entity);
            return true;
        } catch (RuntimeException ex) {
            String errorSummary = ex.getClass().getSimpleName();
            entity.setLastError(errorSummary);
            if (attempt >= entity.getMaxAttempts()) {
                entity.setStatus(MailOutboxStatus.FAILED);
                LOGGER.error("E-mail outbox {} abandonné après {} tentatives ({}).",
                        entity.getId(), attempt, errorSummary);
            } else {
                Duration delay = computeBackoff(properties.getInitialRetryDelay(), attempt);
                entity.setNextAttemptAt(now.plus(delay));
                LOGGER.warn("E-mail outbox {} reporté (tentative {}/{}, prochain essai dans {}).",
                        entity.getId(), attempt, entity.getMaxAttempts(), delay);
            }
            repository.save(entity);
            return false;
        }
    }

    static Duration computeBackoff(Duration initialDelay, int attemptNumber) {
        long multiplier = 1L << Math.min(Math.max(attemptNumber - 1, 0), 20);
        Duration candidate = initialDelay.multipliedBy(multiplier);
        return candidate.compareTo(MAX_RETRY_DELAY) > 0 ? MAX_RETRY_DELAY : candidate;
    }
}
