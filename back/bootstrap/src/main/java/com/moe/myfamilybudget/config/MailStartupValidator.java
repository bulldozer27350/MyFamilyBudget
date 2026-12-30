package com.moe.myfamilybudget.config;

import com.moe.myfamilybudget.infra.mail.MailProperties;
import java.util.Arrays;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * Valide la configuration SMTP au démarrage : en mode {@code MULTI_USER} (hors profil {@code test}),
 * une configuration SMTP absente ou invalide bloque immédiatement le démarrage (MAIL-003).
 */
@Component
public class MailStartupValidator implements InitializingBean {

    private final DeploymentProperties deploymentProperties;
    private final MailProperties mailProperties;
    private final Environment environment;

    public MailStartupValidator(
            DeploymentProperties deploymentProperties,
            MailProperties mailProperties,
            Environment environment) {
        this.deploymentProperties = deploymentProperties;
        this.mailProperties = mailProperties;
        this.environment = environment;
    }

    @Override
    public void afterPropertiesSet() {
        boolean testProfile = Arrays.asList(environment.getActiveProfiles()).contains("test");
        boolean requireMail = deploymentProperties.getMode() == DeploymentMode.MULTI_USER && !testProfile;
        mailProperties.validate(requireMail);
    }
}
