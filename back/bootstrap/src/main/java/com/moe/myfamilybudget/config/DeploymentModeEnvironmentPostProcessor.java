package com.moe.myfamilybudget.config;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.context.config.ConfigDataEnvironmentPostProcessor;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;

/**
 * Valide {@code myfamilybudget.deployment.mode} / {@code MYFAMILYBUDGET_DEPLOYMENT_MODE}
 * avant l'initialisation des beans applicatifs (DEP-001).
 *
 * <p>Aucun basculement silencieux vers un mode par défaut n'est autorisé.</p>
 */
public class DeploymentModeEnvironmentPostProcessor implements EnvironmentPostProcessor, Ordered {

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        validate(environment);
    }

    /**
     * Valide la présence et la valeur du mode de déploiement dans l'environnement Spring.
     */
    public static DeploymentMode validate(ConfigurableEnvironment environment) {
        String rawValue = environment.getProperty(DeploymentMode.PROPERTY_NAME);
        if (rawValue == null || rawValue.isBlank()) {
            rawValue = environment.getProperty(DeploymentMode.ENV_VAR_NAME);
        }
        return DeploymentMode.parse(rawValue);
    }

    @Override
    public int getOrder() {
        return ConfigDataEnvironmentPostProcessor.ORDER + 1;
    }
}
