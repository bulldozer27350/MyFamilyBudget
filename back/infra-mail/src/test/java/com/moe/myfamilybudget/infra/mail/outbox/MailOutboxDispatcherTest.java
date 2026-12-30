package com.moe.myfamilybudget.infra.mail.outbox;

import com.moe.myfamilybudget.application.port.EmailMessage;
import com.moe.myfamilybudget.application.port.EmailSendException;
import com.moe.myfamilybudget.application.port.EmailSenderPort;
import com.moe.myfamilybudget.infra.mail.MailProperties;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class MailOutboxDispatcherTest {

    private static final Instant NOW = Instant.parse("2026-12-30T08:00:00Z");

    @Test
    void marksMessageAsSentOnSuccess() {
        MailOutboxRepository repository = mock(MailOutboxRepository.class);
        EmailSenderPort sender = mock(EmailSenderPort.class);
        MailProperties properties = enabledProperties();
        MailOutboxEntity entity = pendingEntity(0, 5);
        when(repository.findTop20ByStatusAndNextAttemptAtLessThanEqualOrderByNextAttemptAtAsc(
                MailOutboxStatus.PENDING, NOW)).thenReturn(List.of(entity));

        MailOutboxDispatcher dispatcher = new MailOutboxDispatcher(
                repository, sender, properties, Clock.fixed(NOW, ZoneOffset.UTC));

        assertEquals(1, dispatcher.dispatchPending());
        assertEquals(MailOutboxStatus.SENT, entity.getStatus());
        assertEquals(1, entity.getAttempts());
        assertEquals(NOW, entity.getSentAt());
        assertNull(entity.getLastError());
    }

    @Test
    void schedulesRetryWithExponentialBackoffOnTransientFailure() {
        MailOutboxRepository repository = mock(MailOutboxRepository.class);
        EmailSenderPort sender = mock(EmailSenderPort.class);
        doThrow(new EmailSendException("SMTP timeout")).when(sender).send(any(EmailMessage.class));
        MailProperties properties = enabledProperties();
        MailOutboxEntity entity = pendingEntity(1, 5);
        when(repository.findTop20ByStatusAndNextAttemptAtLessThanEqualOrderByNextAttemptAtAsc(
                MailOutboxStatus.PENDING, NOW)).thenReturn(List.of(entity));

        MailOutboxDispatcher dispatcher = new MailOutboxDispatcher(
                repository, sender, properties, Clock.fixed(NOW, ZoneOffset.UTC));

        assertEquals(0, dispatcher.dispatchPending());
        assertEquals(MailOutboxStatus.PENDING, entity.getStatus());
        assertEquals(2, entity.getAttempts());
        assertEquals(NOW.plus(Duration.ofMinutes(2)), entity.getNextAttemptAt());
        assertNotNull(entity.getLastError());
    }

    @Test
    void marksMessageAsFailedWhenMaxAttemptsReached() {
        MailOutboxRepository repository = mock(MailOutboxRepository.class);
        EmailSenderPort sender = mock(EmailSenderPort.class);
        doThrow(new EmailSendException("SMTP down")).when(sender).send(any(EmailMessage.class));
        MailProperties properties = enabledProperties();
        MailOutboxEntity entity = pendingEntity(4, 5);
        when(repository.findTop20ByStatusAndNextAttemptAtLessThanEqualOrderByNextAttemptAtAsc(
                MailOutboxStatus.PENDING, NOW)).thenReturn(List.of(entity));

        MailOutboxDispatcher dispatcher = new MailOutboxDispatcher(
                repository, sender, properties, Clock.fixed(NOW, ZoneOffset.UTC));

        assertEquals(0, dispatcher.dispatchPending());
        assertEquals(MailOutboxStatus.FAILED, entity.getStatus());
        assertEquals(5, entity.getAttempts());
    }

    @Test
    void capsBackoffAtSixHours() {
        assertEquals(Duration.ofMinutes(1), MailOutboxDispatcher.computeBackoff(Duration.ofMinutes(1), 1));
        assertEquals(Duration.ofMinutes(2), MailOutboxDispatcher.computeBackoff(Duration.ofMinutes(1), 2));
        assertEquals(Duration.ofHours(6), MailOutboxDispatcher.computeBackoff(Duration.ofHours(1), 10));
    }

    private static MailProperties enabledProperties() {
        MailProperties properties = new MailProperties();
        properties.setEnabled(true);
        properties.setInitialRetryDelay(Duration.ofMinutes(1));
        return properties;
    }

    private static MailOutboxEntity pendingEntity(int attempts, int maxAttempts) {
        MailOutboxEntity entity = new MailOutboxEntity();
        entity.setId(UUID.randomUUID());
        entity.setRecipient("user@example.net");
        entity.setSubject("Validation");
        entity.setBodyText("Cliquez sur le lien.");
        entity.setStatus(MailOutboxStatus.PENDING);
        entity.setAttempts(attempts);
        entity.setMaxAttempts(maxAttempts);
        entity.setNextAttemptAt(NOW);
        entity.setCreatedAt(NOW);
        return entity;
    }
}
