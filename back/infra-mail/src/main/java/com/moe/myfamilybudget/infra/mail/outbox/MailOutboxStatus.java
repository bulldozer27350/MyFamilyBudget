package com.moe.myfamilybudget.infra.mail.outbox;

/**
 * État d'un message dans la file d'envoi SMTP résiliente (MAIL-005).
 */
public enum MailOutboxStatus {
    PENDING,
    SENT,
    FAILED
}
