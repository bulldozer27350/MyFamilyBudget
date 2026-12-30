package com.moe.myfamilybudget.infra.mail.outbox;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MailOutboxRepository extends JpaRepository<MailOutboxEntity, UUID> {

    Optional<MailOutboxEntity> findByIdempotencyKey(String idempotencyKey);

    List<MailOutboxEntity> findTop20ByStatusAndNextAttemptAtLessThanEqualOrderByNextAttemptAtAsc(
            MailOutboxStatus status, Instant now);
}
