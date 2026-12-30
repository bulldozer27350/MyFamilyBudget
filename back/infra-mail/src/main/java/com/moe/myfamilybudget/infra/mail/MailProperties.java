package com.moe.myfamilybudget.infra.mail;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Propriétés SMTP externalisées par environnement (MAIL-001, MAIL-002).
 *
 * <p>Le mot de passe ({@link #password}) n'est jamais inclus dans {@link #toString()}.</p>
 */
@ConfigurationProperties(prefix = "myfamilybudget.mail")
public class MailProperties {

    private boolean enabled = false;
    private String host;
    private int port = 587;
    private String username;
    private String password;
    private boolean auth = true;
    private boolean starttls = true;
    private boolean ssl = false;
    private String from;
    private String fromName = "MyFamilyBudget";
    private int connectionTimeoutMs = 10_000;
    private int readTimeoutMs = 10_000;
    private int maxAttempts = 5;
    private Duration initialRetryDelay = Duration.ofMinutes(1);
    private Duration dispatchInterval = Duration.ofSeconds(30);

    /**
     * Valide la cohérence de la configuration SMTP.
     * En mode {@code MULTI_USER}, l'envoi d'e-mails est obligatoire (MAIL-003).
     */
    public void validate(boolean multiUser) {
        if (multiUser && !enabled) {
            throw new IllegalStateException(
                    "En mode MULTI_USER, la configuration SMTP est obligatoire "
                            + "(MYFAMILYBUDGET_MAIL_ENABLED=true).");
        }
        if (!enabled) {
            return;
        }
        if (ssl && starttls) {
            throw new IllegalStateException(
                    "Configuration SMTP incohérente : ssl et starttls ne peuvent pas être activés simultanément.");
        }
        if (isBlank(host)) {
            throw new IllegalStateException(
                    "Configuration SMTP invalide : MYFAMILYBUDGET_MAIL_HOST est obligatoire.");
        }
        if (port <= 0 || port > 65535) {
            throw new IllegalStateException(
                    "Configuration SMTP invalide : MYFAMILYBUDGET_MAIL_PORT doit être compris entre 1 et 65535.");
        }
        if (isBlank(from)) {
            throw new IllegalStateException(
                    "Configuration SMTP invalide : MYFAMILYBUDGET_MAIL_FROM est obligatoire.");
        }
        if (auth && isBlank(username)) {
            throw new IllegalStateException(
                    "Configuration SMTP invalide : MYFAMILYBUDGET_MAIL_USERNAME est obligatoire lorsque auth=true.");
        }
    }

    public boolean isConfigured() {
        return enabled && !isBlank(host) && port > 0 && port <= 65535 && !isBlank(from) && !(ssl && starttls)
                && (!auth || !isBlank(username));
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getHost() {
        return host;
    }

    public void setHost(String host) {
        this.host = host;
    }

    public int getPort() {
        return port;
    }

    public void setPort(int port) {
        this.port = port;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public boolean isAuth() {
        return auth;
    }

    public void setAuth(boolean auth) {
        this.auth = auth;
    }

    public boolean isStarttls() {
        return starttls;
    }

    public void setStarttls(boolean starttls) {
        this.starttls = starttls;
    }

    public boolean isSsl() {
        return ssl;
    }

    public void setSsl(boolean ssl) {
        this.ssl = ssl;
    }

    public String getFrom() {
        return from;
    }

    public void setFrom(String from) {
        this.from = from;
    }

    public String getFromName() {
        return fromName;
    }

    public void setFromName(String fromName) {
        this.fromName = fromName;
    }

    public int getConnectionTimeoutMs() {
        return connectionTimeoutMs;
    }

    public void setConnectionTimeoutMs(int connectionTimeoutMs) {
        this.connectionTimeoutMs = connectionTimeoutMs;
    }

    public int getReadTimeoutMs() {
        return readTimeoutMs;
    }

    public void setReadTimeoutMs(int readTimeoutMs) {
        this.readTimeoutMs = readTimeoutMs;
    }

    public int getMaxAttempts() {
        return maxAttempts;
    }

    public void setMaxAttempts(int maxAttempts) {
        this.maxAttempts = maxAttempts;
    }

    public Duration getInitialRetryDelay() {
        return initialRetryDelay;
    }

    public void setInitialRetryDelay(Duration initialRetryDelay) {
        this.initialRetryDelay = initialRetryDelay;
    }

    public Duration getDispatchInterval() {
        return dispatchInterval;
    }

    public void setDispatchInterval(Duration dispatchInterval) {
        this.dispatchInterval = dispatchInterval;
    }

    @Override
    public String toString() {
        return "MailProperties{"
                + "enabled=" + enabled
                + ", host='" + host + '\''
                + ", port=" + port
                + ", auth=" + auth
                + ", starttls=" + starttls
                + ", ssl=" + ssl
                + ", from='" + from + '\''
                + ", password='***'"
                + '}';
    }
}
