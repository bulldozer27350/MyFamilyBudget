package com.moe.myfamilybudget.infra.mail;

import java.util.Map;
import org.springframework.boot.actuate.info.Info;
import org.springframework.boot.actuate.info.InfoContributor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.stereotype.Component;

/**
 * Expose l'état opérationnel non sensible du service SMTP dans {@code /actuator/info}
 * (aucun hôte, identifiant ni mot de passe ; MAIL-003, OPS-002).
 */
@Component
@ConditionalOnClass(InfoContributor.class)
public class MailInfoContributor implements InfoContributor {

    private final MailProperties properties;

    public MailInfoContributor(MailProperties properties) {
        this.properties = properties;
    }

    @Override
    public void contribute(Info.Builder builder) {
        builder.withDetail("mail", Map.of(
                "enabled", properties.isEnabled(),
                "configured", properties.isConfigured()));
    }
}
