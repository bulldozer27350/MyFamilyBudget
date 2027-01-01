package com.moe.myfamilybudget.config;

import java.util.UUID;

import com.moe.myfamilybudget.application.port.EmailMessage;
import com.moe.myfamilybudget.application.port.EmailOutboxPort;

/**
 * Dépose les e-mails de compte dans la file d'envoi. L'adresse publique est configurée
 * explicitement : elle n'est jamais déduite de l'en-tête {@code Host} d'une requête.
 */
public class AccountMailer {

    private final EmailOutboxPort outbox;
    private final String publicUrl;

    public AccountMailer(EmailOutboxPort outbox, String publicUrl) {
        if (publicUrl == null || publicUrl.isBlank()) {
            throw new IllegalStateException("MYFAMILYBUDGET_PUBLIC_URL est obligatoire en mode MULTI_USER "
                    + "(ex. http://192.168.1.42:8080/myfamilybudget).");
        }
        this.outbox = outbox;
        this.publicUrl = publicUrl.strip().replaceAll("/+$", "");
    }

    public void sendEmailVerification(String to, String token) {
        send(to, "MyFamilyBudget — Validez votre adresse e-mail",
                "Pour activer votre compte, ouvrez ce lien (valable 24 heures) :", "verify", token);
    }

    public void sendPasswordReset(String to, String token) {
        send(to, "MyFamilyBudget — Réinitialisation de votre mot de passe",
                "Pour choisir un nouveau mot de passe, ouvrez ce lien (valable 1 heure) :", "reset", token);
    }

    public void sendInvitation(String to, String token) {
        send(to, "MyFamilyBudget — Invitation à rejoindre une famille",
                "Pour créer votre compte, ouvrez ce lien (valable 7 jours) :", "invite", token);
    }

    private void send(String to, String subject, String intro, String action, String token) {
        // Le jeton est placé dans le fragment (#) : il n'apparaît pas dans les journaux HTTP.
        String link = publicUrl + "/login.html#" + action + "=" + token;
        outbox.enqueue(new EmailMessage(to.strip().toLowerCase(java.util.Locale.ROOT), subject,
                "Bonjour,\n\n" + intro + "\n" + link + "\n\n"
                        + "Si vous n'êtes pas à l'origine de cette demande, ignorez ce message.\n",
                action + ":" + UUID.randomUUID()));
    }
}
