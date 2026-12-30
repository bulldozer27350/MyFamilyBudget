package com.moe.myfamilybudget.infra.mail.outbox;

import com.moe.myfamilybudget.application.port.EmailMessage;
import com.moe.myfamilybudget.application.port.EmailOutboxPort;
import com.moe.myfamilybudget.infra.mail.MailProperties;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/**
 * Dépôt transactionnel des messages dans {@code mail_outbox} avec idempotence (MAIL-005).
 */
@Repository
public class JpaEmailOutboxStore implements EmailOutboxPort {

    private final MailOutboxRepository repository;
    private final MailProperties properties;
    private final Clock clock;

    @Autowired
    public JpaEmailOutboxStore(MailOutboxRepository repository, MailProperties properties) {
        this(repository, properties, Clock.systemUTC());
    }

    public JpaEmailOutboxStore(MailOutboxRepository repository, MailProperties properties, Clock clock) {
        this.repository = repository;
        this.properties = properties;
        this.clock = clock;
    }

    @Override
    @Transactional
    public UUID enqueue(EmailMessage message) {
        if (message.idempotencyKey() != null) {
            Optional<MailOutboxEntity> existing = repository.findByIdempotencyKey(message.idempotencyKey());
            if (existing.isPresent()) {
                return existing.get().getId();
            }
        }
        Instant now = clock.instant();
        MailOutboxEntity entity = new MailOutboxEntity();
        entity.setId(UUID.randomUUID());
        entity.setRecipient(message.to());
        entity.setSubject(message.subject());
        entity.setBodyText(message.bodyText());
        entity.setIdempotencyKey(message.idempotencyKey());
        entity.setStatus(MailOutboxStatus.PENDING);
        entity.setAttempts(0);
        entity.setMaxAttempts(properties.getMaxAttempts());
        entity.setNextAttemptAt(now);
        entity.setCreatedAt(now);
        return repository.save(entity).getId();
    }
}
