package com.moe.myfamilybudget.web.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockMultipartFile;

import com.moe.myfamilybudget.domain.bankpointage.core.DefaultBankImportCalculationService;
import com.moe.myfamilybudget.domain.bankpointage.core.DefaultPointageCalculationService;
import com.moe.myfamilybudget.api.model.BankTransactionSplitDto;
import com.moe.myfamilybudget.api.model.ImportBankTransactionsRequestDto;
import com.moe.myfamilybudget.api.model.ReconcilePendingOperations200Response;
import com.moe.myfamilybudget.api.model.SetBankTransactionCategoryRequestDto;
import com.moe.myfamilybudget.api.model.UpdateBankImportLigneRequestDto;
import com.moe.myfamilybudget.application.mapper.PointageMapper;
import com.moe.myfamilybudget.application.mapper.StatementBankImportMapper;
import com.moe.myfamilybudget.domain.bankpointage.model.BankImportModel;
import com.moe.myfamilybudget.application.command.BankImportCommandService;
import com.moe.myfamilybudget.application.usecase.DefaultBankPointageUseCase;
import com.moe.myfamilybudget.application.usecase.bankpointage.BankPointageUseCase;
import com.moe.myfamilybudget.server.internal.adapter.PatrimoinePersistenceAdapter;
import com.moe.myfamilybudget.server.internal.testsupport.InMemoryBankStore;
import com.moe.myfamilybudget.server.internal.testsupport.InMemoryTreasuryStore;
import com.moe.myfamilybudget.server.internal.testsupport.InMemoryWealthStore;
import com.moe.myfamilybudget.server.internal.testsupport.RecordingTransactionRunner;
import com.moe.myfamilybudget.server.internal.testsupport.InMemoryRetirementStore;
import com.moe.myfamilybudget.server.internal.testsupport.InMemoryTaxStore;
import com.moe.myfamilybudget.server.internal.testsupport.CacheBackedAppSettings;

@DisplayName("StatementBankImportServiceImpl OpenAPI Unit Tests")
class StatementBankImportServiceImplTest {

    private final InMemoryBankStore bankStore = new InMemoryBankStore();

    private StatementBankImportServiceImpl service;
    private PendingOperationsServiceImpl pendingService;

    @BeforeEach
    void setUp() {
        // R-83 : la composition de la réponse et l'écriture sont désormais portées par le cas d'usage
        // BankPointageUseCase (implémenté par DefaultBankPointageUseCase) ; ce test ne vérifie que la
        // traduction HTTP du contrôleur. Les deux contrôleurs partagent le même cas d'usage
        // (donc le même bankStore) comme auparavant.
        CacheBackedAppSettings appSettings = new CacheBackedAppSettings();
        InMemoryTreasuryStore treasuryStore = new InMemoryTreasuryStore();
        BankPointageUseCase bankPointageUseCase = new DefaultBankPointageUseCase(
                bankStore, bankStore, treasuryStore,
                new PatrimoinePersistenceAdapter(new InMemoryWealthStore().getDelegate(), treasuryStore.getDelegate()),
                new InMemoryRetirementStore(), new InMemoryTaxStore(), treasuryStore, appSettings, appSettings,
                new BankImportCommandService(bankStore, bankStore, silos -> { }, RecordingTransactionRunner.direct()),
                new DefaultBankImportCalculationService(), new DefaultPointageCalculationService(),
                new StatementBankImportMapper(), new PointageMapper());
        service = new StatementBankImportServiceImpl(bankPointageUseCase, new ExcelToCsvService());
        pendingService = new PendingOperationsServiceImpl(bankPointageUseCase);
    }

    @Test
    @DisplayName("getBankImport returns bank import state")
    void testGetBankImport() {
        ResponseEntity<Object> response = service.getBankImport();

        assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(response.getBody()).isInstanceOf(Map.class);
        @SuppressWarnings("unchecked")
        Map<String, Object> body = (Map<String, Object>) response.getBody();
        assertThat(body).containsKeys("columnMapping", "categories", "rules", "transactions", "pendingOperations");
    }

    @Test
    @DisplayName("findBankTransactions (étape 4) filtre par état de catégorisation et pagine")
    void testFindBankTransactionsFiltersAndPaginates() {
        BankImportModel current = bankStore.getBankImport();
        BankImportModel.BankTransactionModel categorisee = new BankImportModel.BankTransactionModel(
                "tx_cat", "2026-02-01", "Loyer", "", new java.math.BigDecimal("-800.00"), "cat_loyer");
        BankImportModel.BankTransactionModel nonCategorisee = new BankImportModel.BankTransactionModel(
                "tx_non_cat", "2026-02-02", "Virement recu", "", new java.math.BigDecimal("150.00"), null);
        bankStore.updateBankImport(new BankImportModel(
                current.columnMapping(), current.categories(), current.rules(),
                java.util.List.of(categorisee, nonCategorisee), current.pendingOperations(), current.matchings()));

        ResponseEntity<Object> response = service.findBankTransactions(0, 10, false, null, null, null, null, null, null, null);

        assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();
        @SuppressWarnings("unchecked")
        Map<String, Object> body = (Map<String, Object>) response.getBody();
        assertThat(body).containsKeys("transactions", "page", "size", "totalElements", "totalPages");
        @SuppressWarnings("unchecked")
        java.util.List<Map<String, Object>> transactions = (java.util.List<Map<String, Object>>) body.get("transactions");
        assertThat(transactions).extracting(t -> t.get("id")).containsExactly("tx_non_cat");
        assertThat(body.get("totalElements")).isEqualTo(1L);
    }

    @Test
    @DisplayName("findBankTransactions (étape 4) applique la recherche sur le libellé avant la pagination")
    void testFindBankTransactionsSearchIsAppliedBeforePagination() {
        BankImportModel current = bankStore.getBankImport();
        BankImportModel.BankTransactionModel virementLoyer = new BankImportModel.BankTransactionModel(
                "tx_1", "2026-02-01", "Virement Loyer", "", new java.math.BigDecimal("-800.00"), "cat_loyer");
        BankImportModel.BankTransactionModel supermarche = new BankImportModel.BankTransactionModel(
                "tx_2", "2026-02-02", "Supermarché Leclerc", "", new java.math.BigDecimal("-80.00"), null);
        BankImportModel.BankTransactionModel virementSalaire = new BankImportModel.BankTransactionModel(
                "tx_3", "2026-02-03", "Virement Salaire", "", new java.math.BigDecimal("1500.00"), null);
        bankStore.updateBankImport(new BankImportModel(
                current.columnMapping(), current.categories(), current.rules(),
                java.util.List.of(virementLoyer, supermarche, virementSalaire),
                current.pendingOperations(), current.matchings()));

        // Taille de page de 1 : avant le correctif, "tx_1" et "tx_3" (qui matchent "virement") auraient été
        // réparties sur deux pages distinctes du jeu non filtré, chacune filtrée après coup côté client.
        ResponseEntity<Object> firstPageResponse = service.findBankTransactions(0, 1, null, "virement", null, null, null, null, null, null);
        @SuppressWarnings("unchecked")
        Map<String, Object> firstPage = (Map<String, Object>) firstPageResponse.getBody();
        assertThat(firstPage.get("totalElements")).isEqualTo(2L);
        assertThat(firstPage.get("totalPages")).isEqualTo(2);

        ResponseEntity<Object> secondPageResponse = service.findBankTransactions(1, 1, null, "virement", null, null, null, null, null, null);
        @SuppressWarnings("unchecked")
        Map<String, Object> secondPage = (Map<String, Object>) secondPageResponse.getBody();
        @SuppressWarnings("unchecked")
        java.util.List<Map<String, Object>> firstPageTx = (java.util.List<Map<String, Object>>) firstPage.get("transactions");
        @SuppressWarnings("unchecked")
        java.util.List<Map<String, Object>> secondPageTx = (java.util.List<Map<String, Object>>) secondPage.get("transactions");
        assertThat(firstPageTx).extracting(t -> t.get("id")).doesNotContainAnyElementsOf(
                secondPageTx.stream().map(t -> t.get("id")).toList());
        assertThat(java.util.List.of(firstPageTx.get(0).get("id"), secondPageTx.get(0).get("id")))
                .containsExactlyInAnyOrder("tx_1", "tx_3");
    }

    @Test
    @DisplayName("findBankTransactions (étape 4) applique le filtre de catégorie avant la pagination")
    void testFindBankTransactionsCategoryFilterIsAppliedBeforePagination() {
        BankImportModel current = bankStore.getBankImport();
        BankImportModel.BankTransactionModel loyer = new BankImportModel.BankTransactionModel(
                "tx_1", "2026-02-01", "Loyer", "", new java.math.BigDecimal("-800.00"), "cat_loyer");
        BankImportModel.BankTransactionModel supermarche = new BankImportModel.BankTransactionModel(
                "tx_2", "2026-02-02", "Supermarché", "", new java.math.BigDecimal("-80.00"), "cat_courses");
        bankStore.updateBankImport(new BankImportModel(
                current.columnMapping(), current.categories(), current.rules(),
                java.util.List.of(loyer, supermarche), current.pendingOperations(), current.matchings()));

        ResponseEntity<Object> response = service.findBankTransactions(0, 10, null, null, null, null, "cat_loyer", null, null, null);

        @SuppressWarnings("unchecked")
        Map<String, Object> body = (Map<String, Object>) response.getBody();
        @SuppressWarnings("unchecked")
        java.util.List<Map<String, Object>> transactions = (java.util.List<Map<String, Object>>) body.get("transactions");
        assertThat(transactions).extracting(t -> t.get("id")).containsExactly("tx_1");
        assertThat(body.get("totalElements")).isEqualTo(1L);
    }

    @Test
    @DisplayName("findBankTransactions (étape 4) applique le tri par montant avant la pagination")
    void testFindBankTransactionsSortIsAppliedBeforePagination() {
        BankImportModel current = bankStore.getBankImport();
        // Montant croissant (-80, 100, 1500) dans un ordre de date qui n'est pas celui du montant, pour
        // s'assurer que le tri par montant ne retombe pas accidentellement sur le tri par date.
        BankImportModel.BankTransactionModel salaire = new BankImportModel.BankTransactionModel(
                "tx_1", "2026-05-20", "Salaire", "", new java.math.BigDecimal("1500.00"), "cat_salaire");
        BankImportModel.BankTransactionModel loyer = new BankImportModel.BankTransactionModel(
                "tx_2", "2026-03-15", "Loyer", "", new java.math.BigDecimal("-80.00"), "cat_loyer");
        BankImportModel.BankTransactionModel remboursement = new BankImportModel.BankTransactionModel(
                "tx_3", "2026-04-10", "Remboursement", "", new java.math.BigDecimal("100.00"), "cat_courses");
        bankStore.updateBankImport(new BankImportModel(
                current.columnMapping(), current.categories(), current.rules(),
                java.util.List.of(salaire, loyer, remboursement), current.pendingOperations(), current.matchings()));

        // Tri par montant croissant, page de taille 1 : le montant le plus bas doit être sur la première
        // page quelle que soit la date — un tri qui ne porterait que sur la page déjà renvoyée donnerait un
        // ordre incohérent d'une page à l'autre.
        ResponseEntity<Object> firstPageResponse = service.findBankTransactions(0, 1, null, null, null, null, null,
                "amount", "asc", null);
        @SuppressWarnings("unchecked")
        Map<String, Object> firstPageBody = (Map<String, Object>) firstPageResponse.getBody();
        @SuppressWarnings("unchecked")
        java.util.List<Map<String, Object>> firstPageTx = (java.util.List<Map<String, Object>>) firstPageBody
                .get("transactions");
        assertThat(firstPageTx).extracting(t -> t.get("id")).containsExactly("tx_2"); // -80.00

        ResponseEntity<Object> lastPageResponse = service.findBankTransactions(2, 1, null, null, null, null, null,
                "amount", "asc", null);
        @SuppressWarnings("unchecked")
        Map<String, Object> lastPageBody = (Map<String, Object>) lastPageResponse.getBody();
        @SuppressWarnings("unchecked")
        java.util.List<Map<String, Object>> lastPageTx = (java.util.List<Map<String, Object>>) lastPageBody
                .get("transactions");
        assertThat(lastPageTx).extracting(t -> t.get("id")).containsExactly("tx_1"); // 1500.00
    }

    @Test
    @DisplayName("updateBankImportMapping persists new mapping configuration")
    void testUpdateBankImportMapping() {
        Map<String, Object> newMapping = Map.of(
                "delimiter", ";",
                "dateFormat", "YYYY-MM-DD",
                "hasHeader", true,
                "dateCol", 0,
                "labelCol", 1,
                "amountCol", 2
        );

        ResponseEntity<Void> response = service.updateBankImportMapping(newMapping);
        assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();

        BankImportModel stored = bankStore.getBankImport();
        assertThat(stored.columnMapping().dateFormat()).isEqualTo("YYYY-MM-DD");
        assertThat(stored.columnMapping().dateCol()).isEqualTo(0);
        assertThat(stored.columnMapping().labelCol()).isEqualTo(1);
        assertThat(stored.columnMapping().amountCol()).isEqualTo(2);
    }

    @Test
    @DisplayName("importBankCSV imports transactions from CSV multipart file")
    void testImportBankCSV() {
        // First, set up the column mapping
        Map<String, Object> mapping = Map.of(
                "delimiter", ";",
                "dateFormat", "DD/MM/YYYY",
                "hasHeader", true,
                "dateCol", 0,
                "labelCol", 1,
                "amountCol", 2
        );
        service.updateBankImportMapping(mapping);

        String csvContent = "Date;Libelle;Montant\n15/01/2026;Achat Carrefour;-45.50\n";
        MockMultipartFile file = new MockMultipartFile("file", "statement.csv", "text/csv", csvContent.getBytes());

        ResponseEntity<Void> response = service.importBankCSV(file);
        assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();

        BankImportModel stored = bankStore.getBankImport();
        assertThat(stored.transactions()).hasSize(1);
        assertThat(stored.transactions().get(0).label()).isEqualTo("Achat Carrefour");
    }

    @Test
    @DisplayName("updateBankTransactionSplits updates splits for existing transaction")
    void testUpdateBankTransactionSplitsSuccess() {
        // Setup initial transaction
        BankImportModel current = bankStore.getBankImport();
        BankImportModel.BankTransactionModel tx = new BankImportModel.BankTransactionModel(
                "tx_split_1", "2026-01-15", "LECLERC SUPER", "", new java.math.BigDecimal("-100.00"), "cat_default"
        );
        java.util.List<BankImportModel.BankTransactionModel> txs = new java.util.ArrayList<>(current.transactions());
        txs.add(tx);
        bankStore.updateBankImport(new BankImportModel(
                current.columnMapping(), current.categories(), current.rules(), txs, current.pendingOperations(), current.matchings()
        ));
        
        BankTransactionSplitDto split1 = new BankTransactionSplitDto();
        split1.setId("s1");
        split1.setCategoryId("cat_food");
        split1.setAmount(new java.math.BigDecimal("-60.00"));
        split1.setLabel("Courses");
        
        BankTransactionSplitDto split2 = new BankTransactionSplitDto();
        split2.setId("s2");
        split2.setCategoryId("cat_clothes");
        split2.setAmount(new java.math.BigDecimal("-40.00"));
        split2.setLabel("Vêtements");

        // Update with 2 splits: -60 and -40
        java.util.List<BankTransactionSplitDto> splitsBody = java.util.List.of(
                split1, split2
        );

        ResponseEntity<Void> response = service.updateBankTransactionSplits("tx_split_1", splitsBody);
        assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();

        BankImportModel stored = bankStore.getBankImport();
        BankImportModel.BankTransactionModel storedTx = stored.transactions().stream()
                .filter(t -> t.id().equals("tx_split_1"))
                .findFirst().orElseThrow();

        assertThat(storedTx.splits()).hasSize(2);
        assertThat(storedTx.splits().get(0).amount()).isEqualByComparingTo("-60.00");
        assertThat(storedTx.splits().get(0).categoryId()).isEqualTo("cat_food");
        assertThat(storedTx.splits().get(1).amount()).isEqualByComparingTo("-40.00");
        assertThat(storedTx.splits().get(1).categoryId()).isEqualTo("cat_clothes");
    }

    @Test
    @DisplayName("updateBankTransactionSplits returns 400 when splits sum does not match transaction amount")
    void testUpdateBankTransactionSplitsInvalidSum() {
        BankImportModel current = bankStore.getBankImport();
        BankImportModel.BankTransactionModel tx = new BankImportModel.BankTransactionModel(
                "tx_split_2", "2026-01-15", "LECLERC SUPER", "", new java.math.BigDecimal("-100.00"), "cat_default"
        );
        java.util.List<BankImportModel.BankTransactionModel> txs = new java.util.ArrayList<>(current.transactions());
        txs.add(tx);
        bankStore.updateBankImport(new BankImportModel(
                current.columnMapping(), current.categories(), current.rules(), txs, current.pendingOperations(), current.matchings()
        ));

        BankTransactionSplitDto split1 = new BankTransactionSplitDto();
        split1.setId("s1");
        split1.setCategoryId("cat_food");
        split1.setAmount(new java.math.BigDecimal("-50.00"));
        split1.setLabel("Courses");
        
        java.util.List<BankTransactionSplitDto> splitsBody = java.util.List.of(
                split1
        ); // -50 != -100

        ResponseEntity<Void> response = service.updateBankTransactionSplits("tx_split_2", splitsBody);
        assertThat(response.getStatusCode().value()).isEqualTo(400);
    }

    @Test
    @DisplayName("updateBankTransactionSplits returns 404 when transaction is not found")
    void testUpdateBankTransactionSplitsNotFound() {
        ResponseEntity<Void> response = service.updateBankTransactionSplits("unknown_tx", java.util.List.of());
        assertThat(response.getStatusCode().value()).isEqualTo(404);
    }

    @Test
    @DisplayName("getPendingOperations, reconcilePendingOperations and ignorePendingOperation conform to OpenAPI contract")
    void testPendingOperationsAPI() {
        ResponseEntity<Object> getResp = pendingService.getPendingOperations();
        assertThat(getResp.getStatusCode().is2xxSuccessful()).isTrue();

        ResponseEntity<ReconcilePendingOperations200Response> reconcileResp = pendingService.reconcilePendingOperations(Map.of());
        assertThat(reconcileResp.getStatusCode().is2xxSuccessful()).isTrue();

        ResponseEntity<Void> ignoreResp = pendingService.ignorePendingOperation(Map.of("id", "op123"));
        assertThat(ignoreResp.getStatusCode().is2xxSuccessful()).isTrue();
    }

    @Test
    @DisplayName("addBankImportLigne adds category and rule with auto-generated id if not provided")
    void testAddBankImportLigne() {
        // Add Category
        ResponseEntity<Object> catResp = service.addBankImportLigne("categories", Map.of("label", "Alimentation", "kind", "Dépense"));
        assertThat(catResp.getStatusCode().value()).isEqualTo(201);
        @SuppressWarnings("unchecked")
        Map<String, Object> catBody = (Map<String, Object>) catResp.getBody();
        assertThat(catBody).isNotNull();
        assertThat(catBody.get("id")).isNotNull();
        assertThat(catBody.get("label")).isEqualTo("Alimentation");

        BankImportModel stored = bankStore.getBankImport();
        assertThat(stored.categories()).anyMatch(c -> c.label().equals("Alimentation"));

        // Add Rule
        ResponseEntity<Object> ruleResp = service.addBankImportLigne("rules", Map.of("matchText", "AUCHAN", "categoryId", catBody.get("id")));
        assertThat(ruleResp.getStatusCode().value()).isEqualTo(201);
        @SuppressWarnings("unchecked")
        Map<String, Object> ruleBody = (Map<String, Object>) ruleResp.getBody();
        assertThat(ruleBody).isNotNull();
        assertThat(ruleBody.get("id")).isNotNull();
        assertThat(ruleBody.get("matchText")).isEqualTo("AUCHAN");

        stored = bankStore.getBankImport();
        assertThat(stored.rules()).anyMatch(r -> r.matchText().equals("AUCHAN"));

        // Invalid listKey
        ResponseEntity<Object> invalidResp = service.addBankImportLigne("unknown", Map.of());
        assertThat(invalidResp.getStatusCode().value()).isEqualTo(400);
    }

    @Test
    @DisplayName("updateBankImportLigne updates category and rule fields")
    void testUpdateBankImportLigne() {
        // Add category first
        ResponseEntity<Object> catResp = service.addBankImportLigne("categories", Map.of("label", "Resto", "kind", "Dépense"));
        @SuppressWarnings("unchecked")
        String catId = (String) ((Map<String, Object>) catResp.getBody()).get("id");

        UpdateBankImportLigneRequestDto updateCatDto = new UpdateBankImportLigneRequestDto();
        updateCatDto.setField("label");
        updateCatDto.setValue("Restaurants & Sorties");
        ResponseEntity<Void> updateCatResp = service.updateBankImportLigne("categories", catId, updateCatDto);
        assertThat(updateCatResp.getStatusCode().is2xxSuccessful()).isTrue();

        BankImportModel stored = bankStore.getBankImport();
        assertThat(stored.categories()).anyMatch(c -> c.id().equals(catId) && c.label().equals("Restaurants & Sorties"));

        // Add rule first
        ResponseEntity<Object> ruleResp = service.addBankImportLigne("rules", Map.of("matchText", "MCDO", "categoryId", catId));
        @SuppressWarnings("unchecked")
        String ruleId = (String) ((Map<String, Object>) ruleResp.getBody()).get("id");

        UpdateBankImportLigneRequestDto updateRuleDto = new UpdateBankImportLigneRequestDto();
        updateRuleDto.setField("matchText");
        updateRuleDto.setValue("MCDONALDS");
        ResponseEntity<Void> updateRuleResp = service.updateBankImportLigne("rules", ruleId, updateRuleDto);
        assertThat(updateRuleResp.getStatusCode().is2xxSuccessful()).isTrue();

        stored = bankStore.getBankImport();
        assertThat(stored.rules()).anyMatch(r -> r.id().equals(ruleId) && r.matchText().equals("MCDONALDS"));

        // 404 on unknown id
        ResponseEntity<Void> notFoundResp = service.updateBankImportLigne("categories", "unknown_id", updateCatDto);
        assertThat(notFoundResp.getStatusCode().value()).isEqualTo(404);

        ResponseEntity<Void> notFoundRuleResp = service.updateBankImportLigne("rules", "unknown_id", updateRuleDto);
        assertThat(notFoundRuleResp.getStatusCode().value()).isEqualTo(404);
    }

    @Test
    @DisplayName("removeBankImportLigne deletes category and rule")
    void testRemoveBankImportLigne() {
        // Add and remove category
        ResponseEntity<Object> catResp = service.addBankImportLigne("categories", Map.of("label", "TempCat"));
        @SuppressWarnings("unchecked")
        String catId = (String) ((Map<String, Object>) catResp.getBody()).get("id");

        ResponseEntity<Void> removeCatResp = service.removeBankImportLigne("categories", catId);
        assertThat(removeCatResp.getStatusCode().value()).isEqualTo(204);

        BankImportModel stored = bankStore.getBankImport();
        assertThat(stored.categories()).noneMatch(c -> c.id().equals(catId));

        // Add and remove rule
        ResponseEntity<Object> ruleResp = service.addBankImportLigne("rules", Map.of("matchText", "TEMPRULE"));
        @SuppressWarnings("unchecked")
        String ruleId = (String) ((Map<String, Object>) ruleResp.getBody()).get("id");

        ResponseEntity<Void> removeRuleResp = service.removeBankImportLigne("rules", ruleId);
        assertThat(removeRuleResp.getStatusCode().value()).isEqualTo(204);

        stored = bankStore.getBankImport();
        assertThat(stored.rules()).noneMatch(r -> r.id().equals(ruleId));
    }

    @Test
    @DisplayName("setBankImportTransactionCategory updates tx category, creates new rule, and applies rules to other txs")
    void testSetBankImportTransactionCategoryWithNewRule() {
        // Setup initial transactions
        BankImportModel current = bankStore.getBankImport();
        BankImportModel.BankTransactionModel tx1 = new BankImportModel.BankTransactionModel(
                "tx_cat_1", "2026-01-15", "BOULANGERIE PAUL", "", new java.math.BigDecimal("-12.50"), ""
        );
        BankImportModel.BankTransactionModel tx2 = new BankImportModel.BankTransactionModel(
                "tx_cat_2", "2026-01-18", "BOULANGERIE PAUL SUD", "", new java.math.BigDecimal("-8.00"), ""
        );
        bankStore.updateBankImport(new BankImportModel(
                current.columnMapping(), current.categories(), current.rules(),
                java.util.List.of(tx1, tx2), current.pendingOperations(), current.matchings()
        ));

        SetBankTransactionCategoryRequestDto request = new SetBankTransactionCategoryRequestDto();
        request.setCategoryId("cat_boulangerie");
        request.setRuleKeyword("BOULANGERIE");

        ResponseEntity<Void> response = service.setBankImportTransactionCategory("tx_cat_1", request);
        assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();

        BankImportModel stored = bankStore.getBankImport();
        // Check rule created
        assertThat(stored.rules()).anyMatch(r -> r.matchText().equals("BOULANGERIE") && r.categoryId().equals("cat_boulangerie"));
        // Check tx1 categorized
        assertThat(stored.transactions().stream().filter(t -> t.id().equals("tx_cat_1")).findFirst().get().categoryId()).isEqualTo("cat_boulangerie");
        // Check tx2 auto-categorized by the new rule
        assertThat(stored.transactions().stream().filter(t -> t.id().equals("tx_cat_2")).findFirst().get().categoryId()).isEqualTo("cat_boulangerie");
    }

    @Test
    @DisplayName("setBankImportTransactionCategory updates existing rule if keyword already exists (case-insensitive)")
    void testSetBankImportTransactionCategoryWithExistingRuleUpdate() {
        // Setup initial rule and transaction
        BankImportModel current = bankStore.getBankImport();
        BankImportModel.BankImportRuleModel rule = new BankImportModel.BankImportRuleModel("r_exist", "AUCHAN", "cat_old");
        BankImportModel.BankTransactionModel tx = new BankImportModel.BankTransactionModel(
                "tx_auchan", "2026-01-15", "AUCHAN DRIVE", "", new java.math.BigDecimal("-50.00"), ""
        );
        bankStore.updateBankImport(new BankImportModel(
                current.columnMapping(), current.categories(), java.util.List.of(rule),
                java.util.List.of(tx), current.pendingOperations(), current.matchings()
        ));

        SetBankTransactionCategoryRequestDto request = new SetBankTransactionCategoryRequestDto();
        request.setCategoryId("cat_new");
        request.setRuleKeyword("  auchan  "); // with whitespace and lowercase

        ResponseEntity<Void> response = service.setBankImportTransactionCategory("tx_auchan", request);
        assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();

        BankImportModel stored = bankStore.getBankImport();
        // Check rule updated, not duplicated
        assertThat(stored.rules()).hasSize(1);
        assertThat(stored.rules().get(0).categoryId()).isEqualTo("cat_new");
        assertThat(stored.transactions().get(0).categoryId()).isEqualTo("cat_new");
    }

    @Test
    @DisplayName("recalculateBankImportRules applies all existing rules to uncategorized transactions")
    void testRecalculateBankImportRules() {
        BankImportModel current = bankStore.getBankImport();
        BankImportModel.BankImportRuleModel rule = new BankImportModel.BankImportRuleModel("r1", "NETFLIX", "cat_streaming");
        BankImportModel.BankTransactionModel txUncat = new BankImportModel.BankTransactionModel(
                "tx_net", "2026-01-10", "NETFLIX COM", "", new java.math.BigDecimal("-15.99"), ""
        );
        BankImportModel.BankTransactionModel txAlreadyCat = new BankImportModel.BankTransactionModel(
                "tx_manual", "2026-01-11", "NETFLIX COM", "", new java.math.BigDecimal("-15.99"), "cat_custom"
        );
        bankStore.updateBankImport(new BankImportModel(
                current.columnMapping(), current.categories(), java.util.List.of(rule),
                java.util.List.of(txUncat, txAlreadyCat), current.pendingOperations(), current.matchings()
        ));

        ResponseEntity<Void> response = service.recalculateBankImportRules();
        assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();

        BankImportModel stored = bankStore.getBankImport();
        // txUncat should now have cat_streaming
        assertThat(stored.transactions().stream().filter(t -> t.id().equals("tx_net")).findFirst().get().categoryId()).isEqualTo("cat_streaming");
        // txAlreadyCat should keep cat_custom
        assertThat(stored.transactions().stream().filter(t -> t.id().equals("tx_manual")).findFirst().get().categoryId()).isEqualTo("cat_custom");
    }

    @Test
    @DisplayName("importBankTransactions imports parsed rows with explicit colRoles, deduplicates and categorizes")
    void testImportBankTransactions() {
        BankImportModel current = bankStore.getBankImport();
        BankImportModel.BankImportRuleModel rule = new BankImportModel.BankImportRuleModel("r_leclerc", "LECLERC", "cat_supermarche");
        bankStore.updateBankImport(new BankImportModel(
                current.columnMapping(), current.categories(), java.util.List.of(rule),
                java.util.List.of(), current.pendingOperations(), current.matchings()
        ));

        ImportBankTransactionsRequestDto request = new ImportBankTransactionsRequestDto();
        request.setColRoles(java.util.List.of("date", "ignore", "label", "amount"));
        request.setRawRows(java.util.List.of(
                java.util.List.of("15/01/2026", "ignored_col", "LECLERC SUPER", "-85.50"),
                java.util.List.of("16/01/2026", "ignored_col", "PHARMACIE CENTRALE", "-22.10")
        ));
        request.setMapping(Map.of("dateFormat", "DD/MM/YYYY", "delimiter", ";"));

        ResponseEntity<Object> response = service.importBankTransactions(request);
        assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();

        @SuppressWarnings("unchecked")
        Map<String, Object> body = (Map<String, Object>) response.getBody();
        assertThat(body).isNotNull();
        assertThat(body.get("imported")).isEqualTo(2);
        assertThat(body.get("duplicates")).isEqualTo(0);
        assertThat(body.get("autoCategorized")).isEqualTo(1);

        BankImportModel stored = bankStore.getBankImport();
        assertThat(stored.transactions()).hasSize(2);
        assertThat(stored.transactions().get(0).categoryId()).isEqualTo("cat_supermarche");
        assertThat(stored.transactions().get(1).categoryId()).isEmpty();
    }

    @Test
    @DisplayName("forceImportBankTransaction adds the transaction despite being a duplicate, applying rules")
    void testForceImportBankTransactionAppliesRules() {
        BankImportModel current = bankStore.getBankImport();
        BankImportModel.BankImportRuleModel rule = new BankImportModel.BankImportRuleModel("r_edf", "EDF", "cat_energie");
        bankStore.updateBankImport(new BankImportModel(
                current.columnMapping(), current.categories(), java.util.List.of(rule),
                java.util.List.of(), current.pendingOperations(), current.matchings()
        ));

        Map<String, Object> tx = Map.of(
                "id", "tx_dup_1",
                "date", "2026-01-20",
                "label", "EDF FACTURE ELEC",
                "type", "prelevement",
                "amount", "-64.30",
                "categoryId", ""
        );

        ResponseEntity<Object> response = service.forceImportBankTransaction(tx);
        assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();

        @SuppressWarnings("unchecked")
        Map<String, Object> body = (Map<String, Object>) response.getBody();
        assertThat(body.get("id")).isEqualTo("tx_dup_1");
        assertThat(body.get("categoryId")).isEqualTo("cat_energie");

        BankImportModel stored = bankStore.getBankImport();
        assertThat(stored.transactions()).hasSize(1);
        assertThat(stored.transactions().get(0).id()).isEqualTo("tx_dup_1");
        assertThat(stored.transactions().get(0).categoryId()).isEqualTo("cat_energie");
    }

    @Test
    @DisplayName("forceImportBankTransaction appends to existing transactions without touching them")
    void testForceImportBankTransactionKeepsExistingTransactions() {
        BankImportModel current = bankStore.getBankImport();
        BankImportModel.BankTransactionModel existing = new BankImportModel.BankTransactionModel(
                "tx_existing", "2026-01-10", "LOYER", "", new java.math.BigDecimal("-750.00"), "cat_logement"
        );
        bankStore.updateBankImport(new BankImportModel(
                current.columnMapping(), current.categories(), current.rules(),
                java.util.List.of(existing), current.pendingOperations(), current.matchings()
        ));

        Map<String, Object> tx = Map.of(
                "id", "tx_dup_2",
                "date", "2026-01-21",
                "label", "VIREMENT DIVERS",
                "amount", "-30.00"
        );

        ResponseEntity<Object> response = service.forceImportBankTransaction(tx);
        assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();

        BankImportModel stored = bankStore.getBankImport();
        assertThat(stored.transactions()).hasSize(2);
        assertThat(stored.transactions()).anyMatch(t -> t.id().equals("tx_existing"));
        assertThat(stored.transactions()).anyMatch(t -> t.id().equals("tx_dup_2"));
    }
}
