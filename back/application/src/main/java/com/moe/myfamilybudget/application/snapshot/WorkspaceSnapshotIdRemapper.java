package com.moe.myfamilybudget.application.snapshot;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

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
import com.moe.myfamilybudget.api.model.ChargeDto;
import com.moe.myfamilybudget.api.model.IncomeDto;
import com.moe.myfamilybudget.api.model.LoanDto;
import com.moe.myfamilybudget.api.model.ObjectifAllocationDto;
import com.moe.myfamilybudget.api.model.ObjectifDto;
import com.moe.myfamilybudget.api.model.OneOffExpenseDto;
import com.moe.myfamilybudget.api.model.PendingOperationDto;
import com.moe.myfamilybudget.api.model.PlacementDto;
import com.moe.myfamilybudget.api.model.PlacementHistoryEntryDto;
import com.moe.myfamilybudget.api.model.RealEstateDto;
import com.moe.myfamilybudget.api.model.TaxBracketDto;
import com.moe.myfamilybudget.api.model.TaxChildDto;
import com.moe.myfamilybudget.api.model.TransferDto;
import com.moe.myfamilybudget.api.model.VariableIncomeDto;
import com.moe.myfamilybudget.api.model.VariableOverrideDto;

/**
 * Réalloue tous les identifiants locaux d'un export JSON vers de nouveaux identifiants générés
 * côté cible, tout en réécrivant l'ensemble des références intra- et inter-silos (MIG-002).
 *
 * <p>Aucun identifiant présent dans le JSON importé n'est réinjecté comme clé primaire cible.</p>
 */
public final class WorkspaceSnapshotIdRemapper {

    private WorkspaceSnapshotIdRemapper() {
    }

    public static void remapInPlace(BudgetDataDto data) {
        if (data == null) {
            return;
        }

        Map<String, String> assetCategoryIds = new HashMap<>();
        Map<String, String> bankCategoryIds = new HashMap<>();
        Map<String, String> accountIds = new HashMap<>();
        Map<String, String> txIds = new HashMap<>();
        Map<String, String> placementIds = new HashMap<>();
        Map<String, String> budgetLineIds = new HashMap<>();

        // 1. Entités référencées (génération des tables de correspondance)
        if (data.getAssetCategories() != null) {
            for (AssetCategoryDto cat : data.getAssetCategories()) {
                cat.setId(remap(cat.getId(), assetCategoryIds, "acat_"));
            }
        }

        if (data.getPlacements() != null) {
            for (PlacementDto p : data.getPlacements()) {
                p.setId(remap(p.getId(), placementIds, "pat_"));
                if (isNonBlank(p.getCategoryId())) {
                    p.setCategoryId(mapRef(p.getCategoryId(), assetCategoryIds));
                }
                if (p.getHistory() != null) {
                    for (PlacementHistoryEntryDto h : p.getHistory()) {
                        h.setId(newId("hist_"));
                    }
                }
            }
        }

        if (data.getIncomes() != null) {
            for (IncomeDto income : data.getIncomes()) {
                income.setId(remap(income.getId(), budgetLineIds, "inc_"));
            }
        }
        if (data.getCharges() != null) {
            for (ChargeDto charge : data.getCharges()) {
                charge.setId(remap(charge.getId(), budgetLineIds, "chg_"));
            }
        }
        if (data.getOneoff() != null) {
            for (OneOffExpenseDto oneOff : data.getOneoff()) {
                oneOff.setId(remap(oneOff.getId(), budgetLineIds, "one_"));
            }
        }
        if (data.getTransfers() != null) {
            for (TransferDto transfer : data.getTransfers()) {
                transfer.setId(remap(transfer.getId(), budgetLineIds, "trf_"));
            }
        }
        if (data.getLoans() != null) {
            for (LoanDto loan : data.getLoans()) {
                loan.setId(remap(loan.getId(), budgetLineIds, "loan_"));
            }
        }

        // 2. Entités autonomes (nouvel identifiant à chaque import)
        if (data.getRealEstate() != null) {
            for (RealEstateDto re : data.getRealEstate()) {
                re.setId(newId("re_"));
            }
        }
        if (data.getVariableIncomes() != null) {
            for (VariableIncomeDto vi : data.getVariableIncomes()) {
                vi.setId(newId("vinc_"));
            }
        }
        if (data.getVariableOverrides() != null) {
            for (VariableOverrideDto vo : data.getVariableOverrides()) {
                vo.setId(newId("vovr_"));
            }
        }
        if (data.getTaxChildren() != null) {
            for (TaxChildDto child : data.getTaxChildren()) {
                child.setId(newId("tc_"));
            }
        }
        if (data.getTaxBrackets() != null) {
            for (TaxBracketDto bracket : data.getTaxBrackets()) {
                bracket.setId(newId("tb_"));
            }
        }

        // 3. Objectifs (référencent les placements)
        if (data.getObjectifs() != null) {
            for (ObjectifDto obj : data.getObjectifs()) {
                obj.setId(newId("goal_"));
                if (isNonBlank(obj.getSourcePlacementId())) {
                    obj.setSourcePlacementId(mapRef(obj.getSourcePlacementId(), placementIds));
                }
                if (obj.getAllocations() != null) {
                    for (ObjectifAllocationDto alloc : obj.getAllocations()) {
                        alloc.setId(newId("galloc_"));
                        if (isNonBlank(alloc.getPlacementId())) {
                            alloc.setPlacementId(mapRef(alloc.getPlacementId(), placementIds));
                        }
                    }
                }
            }
        }

        // 4. Silo bank-pointage
        BankImportDto bankImport = data.getBankImport();
        if (bankImport != null) {
            if (bankImport.getAccounts() != null) {
                for (AccountDto account : bankImport.getAccounts()) {
                    account.setId(remap(account.getId(), accountIds, "acc_"));
                }
            }
            if (bankImport.getCategories() != null) {
                for (BankImportCategoryDto cat : bankImport.getCategories()) {
                    cat.setId(remap(cat.getId(), bankCategoryIds, "bcat_"));
                }
            }
            if (bankImport.getRules() != null) {
                for (BankImportRuleDto rule : bankImport.getRules()) {
                    rule.setId(newId("rule_"));
                    if (isNonBlank(rule.getCategoryId())) {
                        rule.setCategoryId(mapRef(rule.getCategoryId(), bankCategoryIds));
                    }
                }
            }
            if (bankImport.getTransactions() != null) {
                for (BankTransactionDto tx : bankImport.getTransactions()) {
                    tx.setId(remap(tx.getId(), txIds, "tx_"));
                    if (isNonBlank(tx.getAccountId())) {
                        tx.setAccountId(mapRef(tx.getAccountId(), accountIds));
                    }
                    if (isNonBlank(tx.getCategoryId())) {
                        tx.setCategoryId(mapRef(tx.getCategoryId(), bankCategoryIds));
                    }
                    remapSplits(tx.getSplits(), bankCategoryIds, budgetLineIds);
                }
            }
            if (bankImport.getPendingOperations() != null) {
                for (PendingOperationDto op : bankImport.getPendingOperations()) {
                    op.setId(newId("op_"));
                    if (isNonBlank(op.getAccountId())) {
                        op.setAccountId(mapRef(op.getAccountId(), accountIds));
                    }
                    if (isNonBlank(op.getCategoryId())) {
                        op.setCategoryId(mapRef(op.getCategoryId(), bankCategoryIds));
                    }
                    if (isNonBlank(op.getLinkedTxId())) {
                        op.setLinkedTxId(mapRef(op.getLinkedTxId(), txIds));
                    }
                    if (isNonBlank(op.getBudgetLineId())) {
                        op.setBudgetLineId(mapOptionalRef(op.getBudgetLineId(), budgetLineIds));
                    }
                    remapSplits(op.getSplits(), bankCategoryIds, budgetLineIds);
                }
            }
            if (bankImport.getMatchings() != null) {
                for (BankImportMatchingDto matching : bankImport.getMatchings()) {
                    if (matching.getLinks() == null) {
                        continue;
                    }
                    for (BankImportMatchingLinkDto link : matching.getLinks()) {
                        if (isNonBlank(link.getBudgetLineId())) {
                            link.setBudgetLineId(mapOptionalRef(link.getBudgetLineId(), budgetLineIds));
                        }
                        if (link.getTxIds() != null) {
                            List<String> remappedTxIds = new ArrayList<>(link.getTxIds().size());
                            for (String txId : link.getTxIds()) {
                                remappedTxIds.add(mapRef(txId, txIds));
                            }
                            link.setTxIds(remappedTxIds);
                        }
                    }
                }
            }
        }

        // 5. Références inter-silos trésorerie -> catégories bancaires
        if (data.getIncomes() != null) {
            for (IncomeDto income : data.getIncomes()) {
                if (isNonBlank(income.getCategoryId())) {
                    income.setCategoryId(mapOptionalRef(income.getCategoryId(), bankCategoryIds));
                }
            }
        }
        if (data.getCharges() != null) {
            for (ChargeDto charge : data.getCharges()) {
                if (isNonBlank(charge.getCategoryId())) {
                    charge.setCategoryId(mapOptionalRef(charge.getCategoryId(), bankCategoryIds));
                }
            }
        }
    }

    private static void remapSplits(List<BankTransactionSplitDto> splits,
                                    Map<String, String> bankCategoryIds,
                                    Map<String, String> budgetLineIds) {
        if (splits == null) {
            return;
        }
        for (BankTransactionSplitDto split : splits) {
            split.setId(newId("spl_"));
            if (isNonBlank(split.getCategoryId())) {
                split.setCategoryId(mapRef(split.getCategoryId(), bankCategoryIds));
            }
            if (isNonBlank(split.getBudgetLineId())) {
                split.setBudgetLineId(mapOptionalRef(split.getBudgetLineId(), budgetLineIds));
            }
        }
    }

    private static String remap(String oldId, Map<String, String> idMap, String prefix) {
        String fresh = newId(prefix);
        if (isNonBlank(oldId)) {
            idMap.putIfAbsent(oldId, fresh);
            return idMap.get(oldId);
        }
        return fresh;
    }

    private static String mapRef(String oldRef, Map<String, String> idMap) {
        return idMap.getOrDefault(oldRef, oldRef);
    }

    private static String mapOptionalRef(String oldRef, Map<String, String> idMap) {
        return idMap.getOrDefault(oldRef, oldRef);
    }

    private static String newId(String prefix) {
        return prefix + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }

    private static boolean isNonBlank(String value) {
        return value != null && !value.isBlank();
    }
}
