package com.moe.myfamilybudget.config;

/**
 * Mode de déploiement de MyFamilyBudget, défini hors base de données (DEP-001).
 */
public enum DeploymentMode {
    SINGLE_USER,
    MULTI_USER;

    public static final String PROPERTY_NAME = "myfamilybudget.deployment.mode";
    public static final String ENV_VAR_NAME = "MYFAMILYBUDGET_DEPLOYMENT_MODE";

    /**
     * Analyse strictement la valeur brute du mode de déploiement.
     * Aucune valeur par défaut ni conversion implicite n'est tolérée.
     */
    public static DeploymentMode parse(String rawValue) {
        if (rawValue == null || rawValue.isBlank()) {
            throw new IllegalStateException(
                    "Le mode de déploiement est obligatoire mais absent ou vide. "
                            + "Définissez " + ENV_VAR_NAME + " (ou " + PROPERTY_NAME + ") "
                            + "à SINGLE_USER ou MULTI_USER.");
        }
        return switch (rawValue) {
            case "SINGLE_USER" -> SINGLE_USER;
            case "MULTI_USER" -> MULTI_USER;
            default -> throw new IllegalStateException(
                    "Valeur invalide pour " + ENV_VAR_NAME + " (" + PROPERTY_NAME + ") : '"
                            + rawValue + "'. Valeurs autorisées : SINGLE_USER, MULTI_USER.");
        };
    }
}
