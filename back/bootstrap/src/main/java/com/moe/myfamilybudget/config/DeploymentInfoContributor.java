package com.moe.myfamilybudget.config;

import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.actuate.info.Info;
import org.springframework.boot.actuate.info.InfoContributor;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Expose le mode de déploiement actif dans {@code /actuator/info} (sans aucun secret)
 * et le journalise au démarrage (DEP-001, CFG-002).
 */
@Component
public class DeploymentInfoContributor implements InfoContributor {

    private static final Logger LOGGER = LoggerFactory.getLogger(DeploymentInfoContributor.class);

    private final DeploymentProperties deploymentProperties;

    public DeploymentInfoContributor(DeploymentProperties deploymentProperties) {
        this.deploymentProperties = deploymentProperties;
    }

    @Override
    public void contribute(Info.Builder builder) {
        DeploymentMode mode = deploymentProperties.getMode();
        if (mode != null) {
            builder.withDetail("deployment", Map.of("mode", mode.name()));
        }
    }

    @EventListener(ApplicationReadyEvent.class)
    public void logDeploymentMode() {
        LOGGER.info("Mode de déploiement actif : {}", deploymentProperties.getMode());
    }
}
