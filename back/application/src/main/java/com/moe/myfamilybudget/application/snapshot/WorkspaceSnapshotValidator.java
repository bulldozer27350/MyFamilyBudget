package com.moe.myfamilybudget.application.snapshot;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.moe.myfamilybudget.api.model.AccountDto;
import com.moe.myfamilybudget.api.model.AssetCategoryDto;
import com.moe.myfamilybudget.api.model.BankImportCategoryDto;
import com.moe.myfamilybudget.api.model.BankImportDto;
import com.moe.myfamilybudget.api.model.BankImportMatchingDto;
import com.moe.myfamilybudget.api.model.BankImportMatchingLinkDto;
import com.moe.myfamilybudget.api.model.BankImportRuleDto;
import com.moe.myfamilybudget.api.model.BankTransactionDto;
import com.moe.myfamilybudget.api.model.BankTransactionSplitDto;
import com.moe.myfamilybudget.api.model.BudgetDataDto;
import com.moe.myfamilybudget.api.model.ObjectifAllocationDto;
import com.moe.myfamilybudget.api.model.ObjectifDto;
import com.moe.myfamilybudget.api.model.PendingOperationDto;
import com.moe.myfamilybudget.api.model.PlacementDto;

/**
 * Validateur fail-fast d'un export JSON de Workspace avant toute écriture en base (MIG-002).
 */
public final class WorkspaceSnapshotValidator {

    private static final Set<String> SUPPORTED_VERSIONS = Set.of(WorkspaceSnapshotEnvelope.CURRENT_SCHEMA_VERSION);

    private WorkspaceSnapshotValidator() {
    }

    public static void validateEnvelope(WorkspaceSnapshotEnvelope envelope) {
        List<String> errors = new ArrayList<>();
        if (envelope == null) {
            throw new InvalidWorkspaceSnapshotException(List.of("L'enveloppe d'export est absente."));
        }
        if (envelope.schemaVersion() == null || envelope.schemaVersion().isBlank()) {
            errors.add("La version de schéma (schemaVersion) est absente.");
        } else if (!SUPPORTED_VERSIONS.contains(envelope.schemaVersion())) {
            errors.add("Version de schéma non supportée : " + envelope.schemaVersion()
                    + " (attendue : " + SUPPORTED_VERSIONS + ").");
        }
        if (envelope.data() == null) {
            errors.add("Le bloc 'data' de l'export est absent.");
        } else {
            collectReferenceErrors(envelope.data(), errors);
        }
        if (!errors.isEmpty()) {
            throw new InvalidWorkspaceSnapshotException(errors);
        }
    }

    public static void validateReferences(BudgetDataDto data) {
        if (data == null) {
            throw new InvalidWorkspaceSnapshotException(List.of("Le contenu du budget est absent."));
        }
        List<String> errors = new ArrayList<>();
        collectReferenceErrors(data, errors);
        if (!errors.isEmpty()) {
            throw new InvalidWorkspaceSnapshotException(errors);
        }
    }

    private static void collectReferenceErrors(BudgetDataDto data, List<String> errors) {
        Set<String> assetCategoryIds = collectIds(data.getAssetCategories(), AssetCategoryDto::getId);
        Set<String> placementIds = collectIds(data.getPlacements(), PlacementDto::getId);

        if (data.getPlacements() != null) {
            for (PlacementDto placement : data.getPlacements()) {
                checkRef(placement.getCategoryId(), assetCategoryIds,
                        "placement '" + placement.getId() + "' référence une catégorie d'actif inconnue : ", errors);
            }
        }

        if (data.getObjectifs() != null) {
            for (ObjectifDto objectif : data.getObjectifs()) {
                checkRef(objectif.getSourcePlacementId(), placementIds,
                        "objectif '" + objectif.getId() + "' référence un placement source inconnu : ", errors);
                if (objectif.getAllocations() != null) {
                    for (ObjectifAllocationDto alloc : objectif.getAllocations()) {
                        checkRef(alloc.getPlacementId(), placementIds,
                                "allocation d'objectif '" + alloc.getId() + "' référence un placement inconnu : ", errors);
                    }
                }
            }
        }

        BankImportDto bankImport = data.getBankImport();
        if (bankImport == null) {
            return;
        }

        Set<String> accountIds = collectIds(bankImport.getAccounts(), AccountDto::getId);
        Set<String> bankCategoryIds = collectIds(bankImport.getCategories(), BankImportCategoryDto::getId);
        Set<String> txIds = collectIds(bankImport.getTransactions(), BankTransactionDto::getId);

        if (bankImport.getRules() != null) {
            for (BankImportRuleDto rule : bankImport.getRules()) {
                checkRef(rule.getCategoryId(), bankCategoryIds,
                        "règle bancaire '" + rule.getId() + "' référence une catégorie inconnue : ", errors);
            }
        }

        if (bankImport.getTransactions() != null) {
            for (BankTransactionDto tx : bankImport.getTransactions()) {
                checkRef(tx.getAccountId(), accountIds,
                        "transaction '" + tx.getId() + "' référence un compte inconnu : ", errors);
                checkRef(tx.getCategoryId(), bankCategoryIds,
                        "transaction '" + tx.getId() + "' référence une catégorie inconnue : ", errors);
                if (tx.getSplits() != null) {
                    for (BankTransactionSplitDto split : tx.getSplits()) {
                        checkRef(split.getCategoryId(), bankCategoryIds,
                                "ventilation '" + split.getId() + "' de la transaction '" + tx.getId()
                                        + "' référence une catégorie inconnue : ", errors);
                    }
                }
            }
        }

        if (bankImport.getPendingOperations() != null) {
            for (PendingOperationDto op : bankImport.getPendingOperations()) {
                checkRef(op.getAccountId(), accountIds,
                        "opération en attente '" + op.getId() + "' référence un compte inconnu : ", errors);
                checkRef(op.getCategoryId(), bankCategoryIds,
                        "opération en attente '" + op.getId() + "' référence une catégorie inconnue : ", errors);
                checkRef(op.getLinkedTxId(), txIds,
                        "opération en attente '" + op.getId() + "' référence une transaction inconnue : ", errors);
                if (op.getSplits() != null) {
                    for (BankTransactionSplitDto split : op.getSplits()) {
                        checkRef(split.getCategoryId(), bankCategoryIds,
                                "ventilation '" + split.getId() + "' de l'opération '" + op.getId()
                                        + "' référence une catégorie inconnue : ", errors);
                    }
                }
            }
        }

        if (bankImport.getMatchings() != null) {
            for (BankImportMatchingDto matching : bankImport.getMatchings()) {
                if (matching.getLinks() == null) {
                    continue;
                }
                for (BankImportMatchingLinkDto link : matching.getLinks()) {
                    if (link.getTxIds() == null) {
                        continue;
                    }
                    for (String txId : link.getTxIds()) {
                        checkRef(txId, txIds,
                                "rapprochement '" + matching.getMonth() + "' référence une transaction inconnue : ", errors);
                    }
                }
            }
        }
    }

    private static <T> Set<String> collectIds(List<T> items, java.util.function.Function<T, String> idGetter) {
        Set<String> ids = new HashSet<>();
        if (items == null) {
            return ids;
        }
        for (T item : items) {
            String id = idGetter.apply(item);
            if (isNonBlank(id)) {
                ids.add(id);
            }
        }
        return ids;
    }

    private static void checkRef(String refId, Set<String> knownIds, String messagePrefix, List<String> errors) {
        if (isNonBlank(refId) && !knownIds.contains(refId)) {
            errors.add(messagePrefix + refId);
        }
    }

    private static boolean isNonBlank(String value) {
        return value != null && !value.isBlank();
    }
}
