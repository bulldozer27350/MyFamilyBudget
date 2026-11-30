package com.moe.myfamilybudget.web.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

import com.moe.myfamilybudget.domain.bankpointage.core.DefaultBankImportCalculationService;
import com.moe.myfamilybudget.domain.bankpointage.core.DefaultPointageCalculationService;
import com.moe.myfamilybudget.application.mapper.PointageMapper;
import com.moe.myfamilybudget.application.mapper.StatementBankImportMapper;
import com.moe.myfamilybudget.domain.bankpointage.model.BankImportModel;
import com.moe.myfamilybudget.domain.treasury.model.ChargeModel;
import com.moe.myfamilybudget.domain.treasury.model.TresorerieSettingsModel;
import com.moe.myfamilybudget.application.command.BankImportCommandService;
import com.moe.myfamilybudget.application.usecase.DefaultBankPointageUseCase;
import com.moe.myfamilybudget.application.usecase.bankpointage.BankPointageUseCase;
import com.moe.myfamilybudget.server.internal.adapter.PatrimoinePersistenceAdapter;
import com.moe.myfamilybudget.server.internal.testsupport.InMemoryBankStore;
import com.moe.myfamilybudget.server.internal.testsupport.InMemoryTreasuryStore;
import com.moe.myfamilybudget.server.internal.testsupport.InMemoryWealthStore;
import com.moe.myfamilybudget.server.internal.testsupport.InMemoryRetirementStore;
import com.moe.myfamilybudget.server.internal.testsupport.InMemoryTaxStore;
import com.moe.myfamilybudget.server.internal.testsupport.CacheBackedAppSettings;
import com.moe.myfamilybudget.server.internal.testsupport.RecordingTransactionRunner;

@DisplayName("PendingOperationsServiceImpl OpenAPI Controller Unit Tests")
class PendingOperationsServiceImplTest {

    private final InMemoryBankStore bankStore = new InMemoryBankStore();
    private InMemoryTreasuryStore treasuryStore;

    private PendingOperationsServiceImpl service;

    @BeforeEach
    void setUp() {
        // R-83 : la composition de la réponse et l'écriture sont désormais portées par le cas d'usage
        // BankPointageUseCase (implémenté par DefaultBankPointageUseCase) ; ce test ne vérifie que la
        // traduction HTTP du contrôleur.
        CacheBackedAppSettings appSettings = new CacheBackedAppSettings();
        treasuryStore = new InMemoryTreasuryStore();
        BankPointageUseCase bankPointageUseCase = new DefaultBankPointageUseCase(
                bankStore, bankStore, treasuryStore,
                new PatrimoinePersistenceAdapter(new InMemoryWealthStore().getDelegate(), treasuryStore.getDelegate()),
                new InMemoryRetirementStore(), new InMemoryTaxStore(), treasuryStore, appSettings, appSettings,
                new BankImportCommandService(bankStore, bankStore, silos -> { }, RecordingTransactionRunner.direct()),
                new DefaultBankImportCalculationService(), new DefaultPointageCalculationService(),
                new StatementBankImportMapper(), new PointageMapper());
        service = new PendingOperationsServiceImpl(bankPointageUseCase);
    }

    @Test
    @DisplayName("getPendingOperations returns 200 OK with complete pending operations payload map")
    void testGetPendingOperations() {
        ResponseEntity<Object> response = service.getPendingOperations();

        assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(response.getBody()).isInstanceOf(Map.class);

        @SuppressWarnings("unchecked")
        Map<String, Object> body = (Map<String, Object>) response.getBody();
        assertThat(body).containsKeys(
                "pendingOperations", "transactions", "categories", "rules",
                "charges", "incomes", "oneoff", "settings"
        );
    }

    @Test
    @DisplayName("importPendingCB imports raw rows and updates persistence")
    void testImportPendingCB() {
        Map<String, Object> request = Map.of(
                "rawRows", List.of(
                        List.of("15/01/2026", "CB RESTAURANT LE BISTROT", "-42.50")
                ),
                "colRoles", List.of("date", "label", "amount"),
                "config", Map.of("dateFormat", "DD/MM/YYYY", "usePurchaseDate", false)
        );

        ResponseEntity<Object> response = service.importPendingCB(request);

        assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();
        @SuppressWarnings("unchecked")
        Map<String, Object> summary = (Map<String, Object>) response.getBody();
        assertThat(summary).isNotNull();
        assertThat(summary.get("imported")).isEqualTo(1);

        BankImportModel updated = bankStore.getBankImport();
        assertThat(updated.pendingOperations()).hasSize(1);
        assertThat(updated.pendingOperations().get(0).label()).isEqualTo("CB RESTAURANT LE BISTROT");
    }

    @Test
    @DisplayName("forceImportPendingOperation saves and modifies pending operation with notes, category, and splits")
    void testForceImportAndModifyPendingOperationWithSplits() {
        // 1. Create initial pending operation
        Map<String, Object> newOp = Map.of(
                "id", "op_test_1",
                "date", "2026-06-15",
                "expectedDate", "2026-06-20",
                "type", "cheque",
                "refNumber", "CHQ-123456",
                "label", "Cheque Plomberie",
                "amount", -150.0,
                "categoryId", "cat_logement",
                "notes", "Reparation fuite d'eau",
                "splits", List.of(
                        Map.of("id", "sp_1", "categoryId", "cat_logement", "amount", -100.0, "label", "Main d'oeuvre"),
                        Map.of("id", "sp_2", "categoryId", "cat_divers", "amount", -50.0, "label", "Fournitures")
                )
        );

        ResponseEntity<Void> forceResponse = service.forceImportPendingOperation(newOp);
        assertThat(forceResponse.getStatusCode().is2xxSuccessful()).isTrue();

        BankImportModel current = bankStore.getBankImport();
        assertThat(current.pendingOperations()).hasSize(1);
        BankImportModel.PendingOperationModel saved = current.pendingOperations().get(0);
        assertThat(saved.id()).isEqualTo("op_test_1");
        assertThat(saved.categoryId()).isEqualTo("cat_logement");
        assertThat(saved.notes()).isEqualTo("Reparation fuite d'eau");
        assertThat(saved.splits()).hasSize(2);
        assertThat(saved.splits().get(0).label()).isEqualTo("Main d'oeuvre");
        assertThat(saved.splits().get(1).categoryId()).isEqualTo("cat_divers");

        // 2. Modify existing operation (change category, notes, and splits)
        Map<String, Object> modifiedOp = Map.of(
                "id", "op_test_1",
                "date", "2026-06-18",
                "expectedDate", "2026-06-25",
                "type", "cheque",
                "refNumber", "CHQ-123456-BIS",
                "label", "Cheque Plomberie & Chauffage",
                "amount", -180.0,
                "categoryId", "cat_bricolage",
                "notes", "Note mise à jour avec nouvelle ventilation",
                "splits", List.of(
                        Map.of("id", "sp_1_mod", "categoryId", "cat_bricolage", "amount", -120.0, "label", "Tubulure"),
                        Map.of("id", "sp_2_mod", "categoryId", "cat_energie", "amount", -60.0, "label", "Radiateur")
                )
        );

        ResponseEntity<Void> updateResponse = service.forceImportPendingOperation(modifiedOp);
        assertThat(updateResponse.getStatusCode().is2xxSuccessful()).isTrue();

        // 3. Verify in persistence
        BankImportModel afterUpdate = bankStore.getBankImport();
        assertThat(afterUpdate.pendingOperations()).hasSize(1);
        BankImportModel.PendingOperationModel updatedOp = afterUpdate.pendingOperations().get(0);
        assertThat(updatedOp.id()).isEqualTo("op_test_1");
        assertThat(updatedOp.label()).isEqualTo("Cheque Plomberie & Chauffage");
        assertThat(updatedOp.amount()).isEqualByComparingTo("-180.0");
        assertThat(updatedOp.categoryId()).isEqualTo("cat_bricolage");
        assertThat(updatedOp.notes()).isEqualTo("Note mise à jour avec nouvelle ventilation");
        assertThat(updatedOp.refNumber()).isEqualTo("CHQ-123456-BIS");
        assertThat(updatedOp.splits()).hasSize(2);
        assertThat(updatedOp.splits().get(0).label()).isEqualTo("Tubulure");
        assertThat(updatedOp.splits().get(1).categoryId()).isEqualTo("cat_energie");

        // 4. Verify in getPendingOperations API response
        ResponseEntity<Object> getResp = service.getPendingOperations();
        @SuppressWarnings("unchecked")
        Map<String, Object> body = (Map<String, Object>) getResp.getBody();
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> opsList = (List<Map<String, Object>>) body.get("pendingOperations");
        assertThat(opsList).hasSize(1);
        Map<String, Object> opMap = opsList.get(0);
        assertThat(opMap.get("categoryId")).isEqualTo("cat_bricolage");
        assertThat(opMap.get("notes")).isEqualTo("Note mise à jour avec nouvelle ventilation");
        // PROV-16 : exposition en lecture seule de l'origine ; forceImportPendingOperation ne positionne
        // jamais "treasury-import" (reserve a l'import de previsions, PROV-19, hors perimetre ici).
        assertThat(opMap.get("origin")).isEqualTo("manual");
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> splitsList = (List<Map<String, Object>>) opMap.get("splits");
        assertThat(splitsList).hasSize(2);
        assertThat(splitsList.get(0).get("label")).isEqualTo("Tubulure");
    }

    @Test
    @DisplayName("getTreasuryImportPreview returns only certain charges due this month, excluding already-imported ones (PROV-18)")
    void testGetTreasuryImportPreview() {
        ChargeModel eligibleCharge = new ChargeModel(
                "chg_loyer", "Loyer", new BigDecimal("1200"), "2026-01-01", null,
                null, "cat_logement", "", List.of(5), true);
        ChargeModel notCertainCharge = new ChargeModel(
                "chg_incertain", "Prime non certaine", new BigDecimal("300"), "2026-01-01", null,
                null, "cat_divers", "", List.of(5), false);
        ChargeModel notDueCharge = new ChargeModel(
                "chg_hors_mois", "Assurance", new BigDecimal("600"), "2026-01-01", null,
                null, "cat_assurance", "", List.of(9), true);
        ChargeModel alreadyImportedCharge = new ChargeModel(
                "chg_deja_importee", "Impots fonciers", new BigDecimal("900"), "2026-01-01", null,
                null, "cat_impots", "", List.of(5), true);
        treasuryStore.replace(
                new TresorerieSettingsModel(null, "manual", BigDecimal.ZERO, null, null, null, null),
                List.of(), List.of(eligibleCharge, notCertainCharge, notDueCharge, alreadyImportedCharge),
                List.of(), List.of(), List.of(), List.of());

        // Seedee directement via le silo Banque (et non via forceImportPendingOperation) : PROV-16
        // n'ouvre que la lecture de "origin", aucun endpoint de creation ne le positionne encore a
        // "treasury-import" (reserve a l'import effectif, PROV-19).
        BankImportModel.PendingOperationModel alreadyImportedOp = new BankImportModel.PendingOperationModel(
                "op_deja_importee", "2026-05-01", "2026-05-01", "prelevement", "", "Impots fonciers",
                new BigDecimal("-900"), "cat_impots", "cleared", null, "2026-05-01", "",
                List.of(), "chg_deja_importee", "treasury-import");
        bankStore.replace(new BankImportModel(null, List.of(), List.of(), List.of(), List.of(alreadyImportedOp), List.of()));

        ResponseEntity<Object> response = service.getTreasuryImportPreview("2026-05");

        assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();
        @SuppressWarnings("unchecked")
        Map<String, Object> body = (Map<String, Object>) response.getBody();
        assertThat(body.get("monthISO")).isEqualTo("2026-05");
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> eligibleCharges = (List<Map<String, Object>>) body.get("eligibleCharges");
        assertThat(eligibleCharges).hasSize(1);
        assertThat(eligibleCharges.get(0).get("id")).isEqualTo("chg_loyer");
    }

    @Test
    @DisplayName("importTreasuryCharges creates one pending operation per eligible charge and reports skipped ids (PROV-19)")
    void testImportTreasuryCharges() {
        ChargeModel eligibleCharge = new ChargeModel(
                "chg_loyer", "Loyer", new BigDecimal("1200"), "2026-01-01", null,
                null, "cat_logement", "", List.of(5), true);
        ChargeModel notDueCharge = new ChargeModel(
                "chg_hors_mois", "Assurance", new BigDecimal("600"), "2026-01-01", null,
                null, "cat_assurance", "", List.of(9), true);
        treasuryStore.replace(
                new TresorerieSettingsModel(null, "manual", BigDecimal.ZERO, null, null, null, null),
                List.of(), List.of(eligibleCharge, notDueCharge),
                List.of(), List.of(), List.of(), List.of());

        Map<String, Object> request = Map.of(
                "monthISO", "2026-05",
                "chargeIds", List.of("chg_loyer", "chg_hors_mois", "chg_inconnue"));

        ResponseEntity<Object> response = service.importTreasuryCharges(request);

        assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();
        @SuppressWarnings("unchecked")
        Map<String, Object> body = (Map<String, Object>) response.getBody();
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> imported = (List<Map<String, Object>>) body.get("imported");
        @SuppressWarnings("unchecked")
        List<String> skipped = (List<String>) body.get("skipped");
        assertThat(imported).hasSize(1);
        Map<String, Object> createdOp = imported.get(0);
        assertThat(createdOp.get("budgetLineId")).isEqualTo("chg_loyer");
        assertThat(createdOp.get("origin")).isEqualTo("treasury-import");
        assertThat(createdOp.get("type")).isEqualTo("prelevement");
        assertThat(createdOp.get("date")).isEqualTo("2026-05-01");
        assertThat(skipped).containsExactlyInAnyOrder("chg_hors_mois", "chg_inconnue");

        BankImportModel current = bankStore.getBankImport();
        assertThat(current.pendingOperations()).hasSize(1);
        assertThat(current.pendingOperations().get(0).budgetLineId()).isEqualTo("chg_loyer");

        // Reimporter le meme mois ne cree pas de doublon : PROV-17 exclut desormais chg_loyer.
        ResponseEntity<Object> secondResponse = service.importTreasuryCharges(request);
        @SuppressWarnings("unchecked")
        Map<String, Object> secondBody = (Map<String, Object>) secondResponse.getBody();
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> secondImported = (List<Map<String, Object>>) secondBody.get("imported");
        assertThat(secondImported).isEmpty();
        assertThat(bankStore.getBankImport().pendingOperations()).hasSize(1);
    }

    @Test
    @DisplayName("getPendingOperations exposes source-charge-modified/deleted indicators for treasury-import operations (PROV-20)")
    void testGetPendingOperationsExposesSourceChargeIndicators() {
        ChargeModel unchangedCharge = new ChargeModel(
                "chg_loyer", "Loyer", new BigDecimal("1200"), "2026-01-01", null,
                null, "cat_logement", "", List.of(5), true);
        ChargeModel modifiedCharge = new ChargeModel(
                "chg_assurance", "Assurance", new BigDecimal("900"), "2026-01-01", null,
                null, "cat_assurance", "", List.of(5), true);
        treasuryStore.replace(
                new TresorerieSettingsModel(null, "manual", BigDecimal.ZERO, null, null, null, null),
                List.of(), List.of(unchangedCharge, modifiedCharge),
                List.of(), List.of(), List.of(), List.of());

        BankImportModel.PendingOperationModel unchangedOp = new BankImportModel.PendingOperationModel(
                "op_loyer", "2026-05-01", "2026-05-01", "prelevement", "", "Loyer",
                unchangedCharge.getAmountPerDueOccurrence().negate(), "cat_logement", "cleared", null,
                "2026-05-01", "", List.of(), "chg_loyer", "treasury-import");
        // Importee quand l'assurance valait 600 € (montant divergent de la charge actuelle, 900 €).
        BankImportModel.PendingOperationModel modifiedOp = new BankImportModel.PendingOperationModel(
                "op_assurance", "2026-05-01", "2026-05-01", "prelevement", "", "Assurance",
                new BigDecimal("-600"), "cat_assurance", "cleared", null, "2026-05-01", "",
                List.of(), "chg_assurance", "treasury-import");
        // budgetLineId d'une charge supprimee depuis Tresorerie.
        BankImportModel.PendingOperationModel deletedSourceOp = new BankImportModel.PendingOperationModel(
                "op_impots", "2026-05-01", "2026-05-01", "prelevement", "", "Impots fonciers",
                new BigDecimal("-900"), "cat_impots", "cleared", null, "2026-05-01", "",
                List.of(), "chg_disparue", "treasury-import");
        BankImportModel.PendingOperationModel manualOp = new BankImportModel.PendingOperationModel(
                "op_manuelle", "2026-05-02", "2026-05-02", "cb", "", "Courses",
                new BigDecimal("-50"), "cat_courses", "pending", null, null, "", List.of(), "", "manual");
        bankStore.replace(new BankImportModel(
                null, List.of(), List.of(), List.of(),
                List.of(unchangedOp, modifiedOp, deletedSourceOp, manualOp), List.of()));

        ResponseEntity<Object> response = service.getPendingOperations();

        @SuppressWarnings("unchecked")
        Map<String, Object> body = (Map<String, Object>) response.getBody();
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> opsList = (List<Map<String, Object>>) body.get("pendingOperations");
        assertThat(opsList).hasSize(4);

        Map<String, Map<String, Object>> byId = opsList.stream()
                .collect(java.util.stream.Collectors.toMap(m -> (String) m.get("id"), m -> m));

        assertThat(byId.get("op_loyer").get("sourceChargeModified")).isEqualTo(false);
        assertThat(byId.get("op_loyer").get("sourceChargeDeleted")).isEqualTo(false);

        assertThat(byId.get("op_assurance").get("sourceChargeModified")).isEqualTo(true);
        assertThat(byId.get("op_assurance").get("sourceChargeDeleted")).isEqualTo(false);

        assertThat(byId.get("op_impots").get("sourceChargeModified")).isEqualTo(false);
        assertThat(byId.get("op_impots").get("sourceChargeDeleted")).isEqualTo(true);

        // Opération manuelle : les indicateurs ne sont pas pertinents, toujours à false.
        assertThat(byId.get("op_manuelle").get("sourceChargeModified")).isEqualTo(false);
        assertThat(byId.get("op_manuelle").get("sourceChargeDeleted")).isEqualTo(false);
    }
}
