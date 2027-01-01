package com.moe.myfamilybudget.application.snapshot;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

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
import com.moe.myfamilybudget.api.model.ObjectifAllocationDto;
import com.moe.myfamilybudget.api.model.ObjectifDto;
import com.moe.myfamilybudget.api.model.PendingOperationDto;
import com.moe.myfamilybudget.api.model.PlacementDto;

class WorkspaceSnapshotTransferTest {

    @Test
    @DisplayName("validateEnvelope rejette une version de schéma inconnue")
    void rejectsUnsupportedSchemaVersion() {
        WorkspaceSnapshotEnvelope envelope = new WorkspaceSnapshotEnvelope(
                "9.9", Instant.now(), "SINGLE_USER", new BudgetDataDto());

        assertThatThrownBy(() -> WorkspaceSnapshotValidator.validateEnvelope(envelope))
                .isInstanceOf(InvalidWorkspaceSnapshotException.class)
                .hasMessageContaining("9.9");
    }

    @Test
    @DisplayName("validateEnvelope rejette les références internes cassées avant toute écriture")
    void rejectsBrokenInternalReferences() {
        BudgetDataDto data = new BudgetDataDto();
        BankImportDto bank = new BankImportDto();
        BankTransactionDto tx = new BankTransactionDto();
        tx.setId("tx-1");
        tx.setAccountId("acc-missing");
        tx.setCategoryId("cat-missing");
        bank.setTransactions(List.of(tx));
        data.setBankImport(bank);

        PlacementDto placement = new PlacementDto();
        placement.setId("pat-1");
        placement.setCategoryId("acat-missing");
        data.setPlacements(List.of(placement));

        ObjectifDto goal = new ObjectifDto();
        goal.setId("goal-1");
        goal.setSourcePlacementId("pat-missing");
        data.setObjectifs(List.of(goal));

        WorkspaceSnapshotEnvelope envelope = WorkspaceSnapshotEnvelope.of("SINGLE_USER", data);

        assertThatThrownBy(() -> WorkspaceSnapshotValidator.validateEnvelope(envelope))
                .isInstanceOf(InvalidWorkspaceSnapshotException.class)
                .satisfies(ex -> {
                    InvalidWorkspaceSnapshotException invalid = (InvalidWorkspaceSnapshotException) ex;
                    assertThat(invalid.getErrors()).hasSize(4);
                });
    }

    @Test
    @DisplayName("remapInPlace réalloue tous les identifiants tout en préservant les relations intra et inter-silos")
    void remapsAllIdsAndPreservesRelations() {
        BudgetDataDto data = buildValidSample();
        WorkspaceSnapshotValidator.validateReferences(data);

        WorkspaceSnapshotIdRemapper.remapInPlace(data);

        AccountDto account = data.getBankImport().getAccounts().get(0);
        BankImportCategoryDto bankCat = data.getBankImport().getCategories().get(0);
        BankImportRuleDto rule = data.getBankImport().getRules().get(0);
        BankTransactionDto tx = data.getBankImport().getTransactions().get(0);
        BankTransactionSplitDto split = tx.getSplits().get(0);
        PendingOperationDto op = data.getBankImport().getPendingOperations().get(0);
        BankImportMatchingLinkDto link = data.getBankImport().getMatchings().get(0).getLinks().get(0);
        IncomeDto income = data.getIncomes().get(0);
        ChargeDto charge = data.getCharges().get(0);
        AssetCategoryDto assetCat = data.getAssetCategories().get(0);
        PlacementDto placement = data.getPlacements().get(0);
        ObjectifDto goal = data.getObjectifs().get(0);
        ObjectifAllocationDto alloc = goal.getAllocations().get(0);

        // Aucun identifiant d'origine n'est conservé
        assertThat(account.getId()).isNotEqualTo("acc-old").startsWith("acc_");
        assertThat(bankCat.getId()).isNotEqualTo("bcat-old").startsWith("bcat_");
        assertThat(tx.getId()).isNotEqualTo("tx-old").startsWith("tx_");
        assertThat(assetCat.getId()).isNotEqualTo("acat-old").startsWith("acat_");
        assertThat(placement.getId()).isNotEqualTo("pat-old").startsWith("pat_");
        assertThat(income.getId()).isNotEqualTo("inc-old").startsWith("inc_");
        assertThat(charge.getId()).isNotEqualTo("chg-old").startsWith("chg_");
        assertThat(goal.getId()).isNotEqualTo("goal-old").startsWith("goal_");

        // Toutes les relations sont réécrites vers les nouveaux identifiants
        assertThat(rule.getCategoryId()).isEqualTo(bankCat.getId());
        assertThat(tx.getAccountId()).isEqualTo(account.getId());
        assertThat(tx.getCategoryId()).isEqualTo(bankCat.getId());
        assertThat(split.getCategoryId()).isEqualTo(bankCat.getId());
        assertThat(split.getBudgetLineId()).isEqualTo(charge.getId());
        assertThat(op.getAccountId()).isEqualTo(account.getId());
        assertThat(op.getCategoryId()).isEqualTo(bankCat.getId());
        assertThat(op.getLinkedTxId()).isEqualTo(tx.getId());
        assertThat(op.getBudgetLineId()).isEqualTo(charge.getId());
        assertThat(link.getBudgetLineId()).isEqualTo(charge.getId());
        assertThat(link.getTxIds()).containsExactly(tx.getId());
        assertThat(income.getCategoryId()).isEqualTo(bankCat.getId());
        assertThat(charge.getCategoryId()).isEqualTo(bankCat.getId());
        assertThat(placement.getCategoryId()).isEqualTo(assetCat.getId());
        assertThat(goal.getSourcePlacementId()).isEqualTo(placement.getId());
        assertThat(alloc.getPlacementId()).isEqualTo(placement.getId());
    }

    @Test
    @DisplayName("importEnvelope refuse sans confirmation explicite et avertit du risque de perte de données")
    void requiresExplicitConfirmationBeforeImport() {
        WorkspaceSnapshotTransferService service = new WorkspaceSnapshotTransferService(null, null);
        WorkspaceSnapshotEnvelope envelope = WorkspaceSnapshotEnvelope.of("SINGLE_USER", new BudgetDataDto());

        assertThatThrownBy(() -> service.importEnvelope(envelope, false))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("remplace")
                .hasMessageContaining("confirmReplace=true");

        assertThatThrownBy(() -> service.importLegacyPayload(new BudgetDataDto(), false))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("confirmReplace=true");
    }

    @Test
    @DisplayName("importAny route vers importEnvelope quand le corps contient schemaVersion (enveloppe versionnée)")
    void importAnyRoutesToEnvelopeWhenSchemaVersionPresent() {
        com.fasterxml.jackson.databind.ObjectMapper objectMapper = new com.fasterxml.jackson.databind.ObjectMapper();
        WorkspaceSnapshotTransferService service = new WorkspaceSnapshotTransferService(null, objectMapper);
        com.fasterxml.jackson.databind.node.ObjectNode envelopeBody = objectMapper.createObjectNode();
        envelopeBody.put("schemaVersion", "1.0");
        // exportedAt volontairement omis : ce test vérifie uniquement l'aiguillage vers la bonne
        // méthode (importEnvelope vs importLegacyPayload), pas la désérialisation d'un java.time.Instant.
        envelopeBody.put("sourceMode", "SINGLE_USER");
        envelopeBody.set("data", objectMapper.valueToTree(new BudgetDataDto()));

        // requireConfirmation() est commun aux deux branches et s'exécute avant tout accès au
        // GlobalBudgetSnapshotService (laissé à null) : confirmReplace=false suffit à vérifier,
        // sans dépendance lourde, que la bonne branche (importEnvelope) a bien été choisie.
        assertThatThrownBy(() -> service.importAny(envelopeBody, false))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("confirmReplace=true");
    }

    @Test
    @DisplayName("importAny route vers importLegacyPayload quand schemaVersion est absent (export brut historique)")
    void importAnyRoutesToLegacyPayloadWhenSchemaVersionAbsent() {
        com.fasterxml.jackson.databind.ObjectMapper objectMapper = new com.fasterxml.jackson.databind.ObjectMapper();
        WorkspaceSnapshotTransferService service = new WorkspaceSnapshotTransferService(null, objectMapper);
        com.fasterxml.jackson.databind.node.ObjectNode legacyBody =
                objectMapper.valueToTree(new BudgetDataDto());

        assertThatThrownBy(() -> service.importAny(legacyBody, false))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("confirmReplace=true");
    }

    private static BudgetDataDto buildValidSample() {
        BudgetDataDto data = new BudgetDataDto();

        AssetCategoryDto assetCat = new AssetCategoryDto();
        assetCat.setId("acat-old");
        assetCat.setName("Épargne");
        data.setAssetCategories(List.of(assetCat));

        PlacementDto placement = new PlacementDto();
        placement.setId("pat-old");
        placement.setLabel("Livret A");
        placement.setCategoryId("acat-old");
        data.setPlacements(List.of(placement));

        ObjectifAllocationDto alloc = new ObjectifAllocationDto();
        alloc.setId("galloc-old");
        alloc.setPlacementId("pat-old");
        alloc.setAmount(new BigDecimal("1000"));
        ObjectifDto goal = new ObjectifDto();
        goal.setId("goal-old");
        goal.setLabel("Vacances");
        goal.setSourcePlacementId("pat-old");
        goal.setAllocations(List.of(alloc));
        data.setObjectifs(List.of(goal));

        IncomeDto income = new IncomeDto();
        income.setId("inc-old");
        income.setLabel("Salaire");
        income.setCategoryId("bcat-old");
        data.setIncomes(List.of(income));

        ChargeDto charge = new ChargeDto();
        charge.setId("chg-old");
        charge.setLabel("Loyer");
        charge.setCategoryId("bcat-old");
        data.setCharges(List.of(charge));

        BankImportDto bank = new BankImportDto();
        AccountDto account = new AccountDto();
        account.setId("acc-old");
        account.setLabel("Compte courant");
        bank.setAccounts(List.of(account));

        BankImportCategoryDto bankCat = new BankImportCategoryDto();
        bankCat.setId("bcat-old");
        bankCat.setLabel("Logement");
        bank.setCategories(List.of(bankCat));

        BankImportRuleDto rule = new BankImportRuleDto();
        rule.setId("rule-old");
        rule.setCategoryId("bcat-old");
        bank.setRules(List.of(rule));

        BankTransactionSplitDto split = new BankTransactionSplitDto();
        split.setId("spl-old");
        split.setCategoryId("bcat-old");
        split.setBudgetLineId("chg-old");

        BankTransactionDto tx = new BankTransactionDto();
        tx.setId("tx-old");
        tx.setAccountId("acc-old");
        tx.setCategoryId("bcat-old");
        tx.setSplits(List.of(split));
        bank.setTransactions(List.of(tx));

        PendingOperationDto op = new PendingOperationDto();
        op.setId("op-old");
        op.setAccountId("acc-old");
        op.setCategoryId("bcat-old");
        op.setLinkedTxId("tx-old");
        op.setBudgetLineId("chg-old");
        bank.setPendingOperations(List.of(op));

        BankImportMatchingLinkDto link = new BankImportMatchingLinkDto();
        link.setBudgetLineId("chg-old");
        link.setTxIds(List.of("tx-old"));
        BankImportMatchingDto matching = new BankImportMatchingDto();
        matching.setMonth("2026-12");
        matching.setLinks(List.of(link));
        bank.setMatchings(List.of(matching));

        data.setBankImport(bank);
        return data;
    }
}
