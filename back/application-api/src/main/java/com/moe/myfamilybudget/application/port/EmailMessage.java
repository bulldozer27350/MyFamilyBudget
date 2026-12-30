package com.moe.myfamilybudget.application.port;

import java.util.Objects;

/**
 * Représente un e-mail texte à envoyer via la capacité SMTP transverse (MAIL-001).
 */
public record EmailMessage(
        String to,
        String subject,
        String bodyText,
        String idempotencyKey
) {
    public EmailMessage {
        Objects.requireNonNull(to, "Le destinataire (to) est obligatoire");
        Objects.requireNonNull(subject, "Le sujet (subject) est obligatoire");
        Objects.requireNonNull(bodyText, "Le contenu (bodyText) est obligatoire");
        if (to.isBlank() || !to.contains("@")) {
            throw new IllegalArgumentException("Adresse destinataire invalide");
        }
        if (subject.isBlank()) {
            throw new IllegalArgumentException("Le sujet de l'e-mail ne peut pas être vide");
        }
        if (bodyText.isBlank()) {
            throw new IllegalArgumentException("Le contenu de l'e-mail ne peut pas être vide");
        }
        to = to.strip();
        subject = subject.strip();
        idempotencyKey = (idempotencyKey == null || idempotencyKey.isBlank()) ? null : idempotencyKey.strip();
    }

    public EmailMessage(String to, String subject, String bodyText) {
        this(to, subject, bodyText, null);
    }
}
