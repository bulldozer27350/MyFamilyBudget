package com.moe.myfamilybudget.application.usecase.system;

import java.util.List;
import java.util.Map;

/**
 * CPT-21B : import d'une sauvegarde complète avec arbitrage sur les comptes courants
 * (doc/architecture/35-backlog-comptes-courants-multiples.md, section 3.8). Distinct de
 * {@link SystemUseCase#importBudget}, dont le comportement ne change pas.
 */
public interface BudgetImportUseCase {

    /** Analyse en lecture seule : aucune écriture. */
    BudgetImportAnalysis analyze(Map<String, Object> snapshot);

    /**
     * Importe la sauvegarde selon les choix de l'utilisateur, tout ou rien.
     *
     * @param snapshot sauvegarde complète
     * @param accountIdsToImport comptes inconnus à créer ; les autres sont ignorés avec leurs lignes
     * @param fallbackAccountId compte des lignes sans compte, {@code null} si non désigné
     * @return l'instantané du budget après import
     * @throws IllegalArgumentException si un choix est invalide ou manquant (aucune écriture)
     */
    Map<String, Object> importWithAccountChoices(Map<String, Object> snapshot, List<String> accountIdsToImport,
            String fallbackAccountId);
}
