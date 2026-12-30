package com.moe.myfamilybudget.application.port;

/**
 * Exception contrôlée lors d'un échec d'envoi SMTP, sans divulgation de secret (MAIL-003).
 */
public class EmailSendException extends RuntimeException {

    public EmailSendException(String message) {
        super(message);
    }

    public EmailSendException(String message, Throwable cause) {
        super(message, cause);
    }
}
