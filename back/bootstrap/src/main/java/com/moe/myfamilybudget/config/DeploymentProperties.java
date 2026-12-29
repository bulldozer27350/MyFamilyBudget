package com.moe.myfamilybudget.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Propriétés de déploiement externes de MyFamilyBudget (DEP-001).
 */
@Component
@ConfigurationProperties(prefix = "myfamilybudget.deployment")
public class DeploymentProperties {

    private DeploymentMode mode;

    public DeploymentMode getMode() {
        return mode;
    }

    public void setMode(DeploymentMode mode) {
        this.mode = mode;
    }
}
