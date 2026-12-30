package com.moe.myfamilybudget.application.port;

/**
 * Port transverse d'envoi immédiat d'e-mail, implémenté par {@code back/infra-mail} (MAIL-001).
 */
public interface EmailSenderPort {

    void send(EmailMessage message);
}
