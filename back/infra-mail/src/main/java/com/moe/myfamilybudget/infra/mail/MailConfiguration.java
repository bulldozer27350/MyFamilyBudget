package com.moe.myfamilybudget.infra.mail;

import com.moe.myfamilybudget.application.port.EmailSenderPort;
import java.util.Properties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;

/**
 * Configuration Spring du client SMTP transverse (MAIL-001, MAIL-002).
 */
@Configuration
@EnableConfigurationProperties(MailProperties.class)
public class MailConfiguration {

    @Bean
    public JavaMailSender javaMailSender(MailProperties properties) {
        JavaMailSenderImpl sender = new JavaMailSenderImpl();
        if (properties.getHost() != null) {
            sender.setHost(properties.getHost());
        }
        sender.setPort(properties.getPort());
        if (properties.getUsername() != null) {
            sender.setUsername(properties.getUsername());
        }
        if (properties.getPassword() != null) {
            sender.setPassword(properties.getPassword());
        }
        sender.setDefaultEncoding("UTF-8");

        Properties javaMailProps = sender.getJavaMailProperties();
        javaMailProps.put("mail.transport.protocol", "smtp");
        javaMailProps.put("mail.smtp.auth", String.valueOf(properties.isAuth()));
        javaMailProps.put("mail.smtp.starttls.enable", String.valueOf(properties.isStarttls()));
        javaMailProps.put("mail.smtp.starttls.required", String.valueOf(properties.isStarttls()));
        javaMailProps.put("mail.smtp.ssl.enable", String.valueOf(properties.isSsl()));
        javaMailProps.put("mail.smtp.connectiontimeout", String.valueOf(properties.getConnectionTimeoutMs()));
        javaMailProps.put("mail.smtp.timeout", String.valueOf(properties.getReadTimeoutMs()));
        javaMailProps.put("mail.smtp.writetimeout", String.valueOf(properties.getReadTimeoutMs()));
        return sender;
    }

    @Bean
    public EmailSenderPort emailSenderPort(JavaMailSender javaMailSender, MailProperties properties) {
        return new SmtpEmailSenderAdapter(javaMailSender, properties);
    }
}
