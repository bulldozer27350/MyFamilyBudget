package com.moe.myfamilybudget.application.port;

import java.util.UUID;

/**
 * Port de dépôt transactionnel dans la file d'envoi résiliente (outbox, MAIL-005).
 */
public interface EmailOutboxPort {

    /**
     * Enregistre un e-mail à envoyer de manière asynchrone et résiliente.
     * Si {@link EmailMessage#idempotencyKey()} est déjà présent, retourne l'identifiant existant.
     */
    UUID enqueue(EmailMessage message);
}
