package com.moe.myfamilybudget.infra.mail;

import com.moe.myfamilybudget.application.port.EmailMessage;
import com.moe.myfamilybudget.application.port.EmailSendException;
import com.moe.myfamilybudget.application.port.EmailSenderPort;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import java.nio.charset.StandardCharsets;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;

/**
 * Adaptateur SMTP implémentant {@link EmailSenderPort} sans divulguer aucun secret
 * dans les messages d'erreur ou les journaux (MAIL-001, MAIL-003).
 */
public class SmtpEmailSenderAdapter implements EmailSenderPort {

    private static final Logger LOGGER = LoggerFactory.getLogger(SmtpEmailSenderAdapter.class);

    private final JavaMailSender mailSender;
    private final MailProperties properties;

    public SmtpEmailSenderAdapter(JavaMailSender mailSender, MailProperties properties) {
        this.mailSender = mailSender;
        this.properties = properties;
    }

    @Override
    public void send(EmailMessage message) {
        if (!properties.isEnabled()) {
            throw new EmailSendException("Le service d'envoi d'e-mails SMTP est désactivé.");
        }
        try {
            MimeMessage mimeMessage = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mimeMessage, false, StandardCharsets.UTF_8.name());
            if (properties.getFromName() != null && !properties.getFromName().isBlank()) {
                helper.setFrom(new InternetAddress(properties.getFrom(), properties.getFromName(), StandardCharsets.UTF_8.name()));
            } else {
                helper.setFrom(properties.getFrom());
            }
            helper.setTo(message.to());
            helper.setSubject(message.subject());
            helper.setText(message.bodyText(), false);
            mailSender.send(mimeMessage);
        } catch (Exception ex) {
            LOGGER.warn("Échec d'envoi SMTP ({}:{}) : {}",
                    properties.getHost(), properties.getPort(), ex.getClass().getSimpleName());
            throw new EmailSendException("Échec de l'envoi de l'e-mail via SMTP.", ex);
        }
    }
}
