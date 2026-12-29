package com.moe.myfamilybudget.application.usecase.system;

import java.util.List;

/**
 * CPT-21B (doc/architecture/35-backlog-comptes-courants-multiples.md, section 3.8) : ce qu'il faut
 * trancher avant d'importer une sauvegarde.
 *
 * @param unknownAccounts comptes de la sauvegarde absents de la base
 * @param fallbackAccountRequired vrai s'il faut désigner le compte des lignes sans compte
 * @param unassignedTransactionCount transactions sans compte utilisable
 * @param unassignedPendingOperationCount opérations en attente sans compte utilisable
 */
public record BudgetImportAnalysis(
        List<UnknownAccount> unknownAccounts,
        boolean fallbackAccountRequired,
        int unassignedTransactionCount,
        int unassignedPendingOperationCount) {

    /** Compte de la sauvegarde absent de la base, avec le nombre de lignes qui le désignent. */
    public record UnknownAccount(String id, String label, int transactionCount, int pendingOperationCount) {
    }
}
