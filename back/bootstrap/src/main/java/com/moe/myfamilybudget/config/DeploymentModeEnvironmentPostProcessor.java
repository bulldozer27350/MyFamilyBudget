package com.moe.myfamilybudget.config;

import java.util.Arrays;
import java.util.Locale;
import java.util.Map;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.context.config.ConfigDataEnvironmentPostProcessor;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

/**
 * Valide {@code myfamilybudget.deployment.mode} / {@code MYFAMILYBUDGET_DEPLOYMENT_MODE}
 * avant l'initialisation des beans applicatifs (DEP-001) et applique les garde-fous de
 * compatibilité base de données / mode (DEP-004).
 *
 * <p>Aucun basculement silencieux vers un mode par défaut n'est autorisé.</p>
 */
public class DeploymentModeEnvironmentPostProcessor implements EnvironmentPostProcessor, Ordered {

    static final String GUARD_PROPERTY_SOURCE = "mfbDeploymentGuards";
    private static final String H2_JDBC_PREFIX = "jdbc:h2:";
    private static final String H2_DRIVER_CLASS = "org.h2.Driver";
    private static final String H2_CONSOLE_ENABLED = "spring.h2.console.enabled";
    private static final String TEST_PROFILE = "test";

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        DeploymentMode mode = validate(environment);
        applyDatabaseGuards(environment, mode);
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

    /**
     * En mode MULTI_USER, désactive systématiquement la console H2 et interdit H2 hors profil {@code test}.
     */
    public static void applyDatabaseGuards(ConfigurableEnvironment environment, DeploymentMode mode) {
        if (mode != DeploymentMode.MULTI_USER) {
            return;
        }
        environment.getPropertySources().addFirst(
                new MapPropertySource(GUARD_PROPERTY_SOURCE, Map.of(H2_CONSOLE_ENABLED, "false")));

        if (isH2Datasource(environment) && !isTestProfileActive(environment)) {
            throw new IllegalStateException(
                    "Le mode MULTI_USER ne peut pas démarrer avec H2 hors profil 'test' "
                            + "(H2 ne supporte pas Row-Level Security). Configurez PostgreSQL.");
        }
    }

    private static boolean isH2Datasource(ConfigurableEnvironment environment) {
        String url = environment.getProperty("spring.datasource.url", "");
        String driver = environment.getProperty("spring.datasource.driver-class-name", "");
        return url.toLowerCase(Locale.ROOT).startsWith(H2_JDBC_PREFIX)
                || H2_DRIVER_CLASS.equals(driver.strip());
    }

    private static boolean isTestProfileActive(ConfigurableEnvironment environment) {
        return Arrays.stream(environment.getActiveProfiles())
                .anyMatch(TEST_PROFILE::equals);
    }

    @Override
    public int getOrder() {
        return ConfigDataEnvironmentPostProcessor.ORDER + 1;
    }
}
