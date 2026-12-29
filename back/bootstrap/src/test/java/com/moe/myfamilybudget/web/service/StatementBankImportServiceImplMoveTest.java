package com.moe.myfamilybudget.web.service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

import com.moe.myfamilybudget.api.model.MoveBankTransactionsRequestDto;
import com.moe.myfamilybudget.application.command.BankImportCommandService;
import com.moe.myfamilybudget.application.mapper.PointageMapper;
import com.moe.myfamilybudget.application.mapper.StatementBankImportMapper;
import com.moe.myfamilybudget.application.usecase.DefaultBankPointageUseCase;
import com.moe.myfamilybudget.application.usecase.bankpointage.BankPointageUseCase;
import com.moe.myfamilybudget.domain.bankpointage.port.BankProvisionStore;
import com.moe.myfamilybudget.domain.bankpointage.core.DefaultBankImportCalculationService;
import com.moe.myfamilybudget.domain.bankpointage.core.DefaultPointageCalculationService;
import com.moe.myfamilybudget.domain.bankpointage.model.Account;
import com.moe.myfamilybudget.domain.bankpointage.model.BankImportModel;
import com.moe.myfamilybudget.server.internal.adapter.PatrimoinePersistenceAdapter;
import com.moe.myfamilybudget.server.internal.testsupport.CacheBackedAppSettings;
import com.moe.myfamilybudget.server.internal.testsupport.InMemoryAccountStore;
import com.moe.myfamilybudget.server.internal.testsupport.InMemoryBankStore;
import com.moe.myfamilybudget.server.internal.testsupport.InMemoryRetirementStore;
import com.moe.myfamilybudget.server.internal.testsupport.InMemoryTaxStore;
import com.moe.myfamilybudget.server.internal.testsupport.InMemoryTreasuryStore;
import com.moe.myfamilybudget.server.internal.testsupport.InMemoryWealthStore;
import com.moe.myfamilybudget.server.internal.testsupport.RecordingTransactionRunner;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * CPT-10 (back/doc/architecture/35-backlog-comptes-courants-multiples.md, section 3.3) : déplacement
 * d'une transaction vers un autre compte, même gabarit que
 * {@link StatementBankImportServiceImplAccountTest} (CPT-07).
 */
@DisplayName("StatementBankImportServiceImpl — déplacement vers un autre compte (CPT-10)")
class StatementBankImportServiceImplMoveTest {

    private InMemoryBankStore bankStore;
    private InMemoryAccountStore accountStore;
    private StatementBankImportServiceImpl service;

    @BeforeEach
    void setUp() {
        bankStore = new InMemoryBankStore();
        accountStore = new InMemoryAccountStore();
        CacheBackedAppSettings appSettings = new CacheBackedAppSettings();
        InMemoryTreasuryStore treasuryStore = new InMemoryTreasuryStore();
        BankPointageUseCase bankPointageUseCase = new DefaultBankPointageUseCase(
                bankStore, bankStore, treasuryStore,
                new PatrimoinePersistenceAdapter(new InMemoryWealthStore().getDelegate(), treasuryStore.getDelegate()),
                new InMemoryRetirementStore(), new InMemoryTaxStore(), treasuryStore, appSettings, appSettings,
                new BankImportCommandService(bankStore, bankStore, silos -> { }, RecordingTransactionRunner.direct()),
                new DefaultBankImportCalculationService(), new DefaultPointageCalculationService(),
                new StatementBankImportMapper(), new PointageMapper(),
                (BankProvisionStore) null, accountStore);
        service = new StatementBankImportServiceImpl(bankPointageUseCase, new ExcelToCsvService());
    }

    private void seedTransaction(String id, String date, String label, String amount) {
        BankImportModel current = bankStore.getBankImport();
        List<BankImportModel.BankTransactionModel> transactions = new java.util.ArrayList<>(current.transactions());
        transactions.add(new BankImportModel.BankTransactionModel(id, date, label, "", new BigDecimal(amount), ""));
        bankStore.replace(new BankImportModel(current.columnMapping(), current.categories(), current.rules(),
                transactions, current.pendingOperations(), current.matchings()));
    }

    private ResponseEntity<Object> move(List<String> ids, String targetAccountId, Map<String, String> resolutions) {
        MoveBankTransactionsRequestDto dto = new MoveBankTransactionsRequestDto();
        dto.setTransactionIds(ids);
        dto.setTargetAccountId(targetAccountId);
        dto.setResolutions(resolutions != null
                ? resolutions.entrySet().stream()
                        .collect(Collectors.toMap(Map.Entry::getKey,
                                e -> MoveBankTransactionsRequestDto.InnerEnum.fromValue(e.getValue())))
                : null);
        return service.moveBankTransactions(dto);
    }

    @Test
    @DisplayName("compte de destination inconnu : 400, rien n'est déplacé")
    void testUnknownTargetAccountRejected() {
        seedTransaction("tx1", "2026-01-15", "LOYER", "-650.00");

        ResponseEntity<Object> response = move(List.of("tx1"), "inconnu", null);

        assertThat(response.getStatusCode().value()).isEqualTo(400);
        assertThat(bankStore.accountIdOf("tx1")).isNull();
    }

    @Test
    @DisplayName("aucun doublon dans le compte de destination : déplacement immédiat, rattachement du compte")
    void testMoveWithoutConflict() {
        Account target = accountStore.create("Compte joint");
        seedTransaction("tx1", "2026-01-15", "LOYER", "-650.00");

        ResponseEntity<Object> response = move(List.of("tx1"), target.id(), null);

        assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();
        Map<String, Object> body = (Map<String, Object>) response.getBody();
        assertThat((List<String>) body.get("moved")).containsExactly("tx1");
        assertThat((List<?>) body.get("conflicts")).isEmpty();
        assertThat(bankStore.accountIdOf("tx1")).isEqualTo(target.id());
        assertThat(bankStore.getBankImport().transactions()).hasSize(1);
    }

    @Test
    @DisplayName("doublon détecté sans résolution fournie : rien n'est déplacé, le conflit est renvoyé")
    void testConflictWithoutResolutionIsReported() {
        Account target = accountStore.create("Compte joint");
        seedTransaction("tx-existing", "2026-01-15", "LOYER", "-650.00");
        bankStore.assignAccountToTransactions(List.of("tx-existing"), target.id());
        seedTransaction("tx-moved", "2026-01-15", "LOYER", "-650.00");

        ResponseEntity<Object> response = move(List.of("tx-moved"), target.id(), null);

        assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();
        Map<String, Object> body = (Map<String, Object>) response.getBody();
        assertThat((List<String>) body.get("moved")).isEmpty();
        List<Map<String, Object>> conflicts = (List<Map<String, Object>>) body.get("conflicts");
        assertThat(conflicts).hasSize(1);
        assertThat(conflicts.get(0).get("transactionId")).isEqualTo("tx-moved");
        assertThat(bankStore.accountIdOf("tx-moved")).isNull();
        assertThat(bankStore.getBankImport().transactions()).hasSize(2);
    }

    @Test
    @DisplayName("résolution \"force\" : les deux transactions coexistent dans le compte de destination")
    void testConflictForceResolution() {
        Account target = accountStore.create("Compte joint");
        seedTransaction("tx-existing", "2026-01-15", "LOYER", "-650.00");
        bankStore.assignAccountToTransactions(List.of("tx-existing"), target.id());
        seedTransaction("tx-moved", "2026-01-15", "LOYER", "-650.00");

        ResponseEntity<Object> response = move(List.of("tx-moved"), target.id(), Map.of("tx-moved", "force"));

        Map<String, Object> body = (Map<String, Object>) response.getBody();
        assertThat((List<String>) body.get("moved")).containsExactly("tx-moved");
        assertThat(bankStore.accountIdOf("tx-moved")).isEqualTo(target.id());
        assertThat(bankStore.getBankImport().transactions()).hasSize(2);
    }

    @Test
    @DisplayName("résolution \"abandon\" : rien ne change")
    void testConflictAbandonResolution() {
        Account target = accountStore.create("Compte joint");
        seedTransaction("tx-existing", "2026-01-15", "LOYER", "-650.00");
        bankStore.assignAccountToTransactions(List.of("tx-existing"), target.id());
        seedTransaction("tx-moved", "2026-01-15", "LOYER", "-650.00");

        ResponseEntity<Object> response = move(List.of("tx-moved"), target.id(), Map.of("tx-moved", "abandon"));

        Map<String, Object> body = (Map<String, Object>) response.getBody();
        assertThat((List<String>) body.get("moved")).isEmpty();
        assertThat(bankStore.accountIdOf("tx-moved")).isNull();
        assertThat(bankStore.getBankImport().transactions()).hasSize(2);
    }

    @Test
    @DisplayName("résolution \"merge\" : la transaction déplacée est supprimée, celle conservée récupère le commentaire si vide")
    void testConflictMergeResolution() {
        Account target = accountStore.create("Compte joint");
        seedTransaction("tx-existing", "2026-01-15", "LOYER", "-650.00");
        bankStore.assignAccountToTransactions(List.of("tx-existing"), target.id());
        seedTransaction("tx-moved", "2026-01-15", "LOYER", "-650.00");
        bankStore.replace(withComment(bankStore.getBankImport(), "tx-moved", "Virement du 15"));

        ResponseEntity<Object> response = move(List.of("tx-moved"), target.id(), Map.of("tx-moved", "merge"));

        Map<String, Object> body = (Map<String, Object>) response.getBody();
        assertThat((List<String>) body.get("moved")).containsExactly("tx-moved");
        List<BankImportModel.BankTransactionModel> remaining = bankStore.getBankImport().transactions();
        assertThat(remaining).extracting(BankImportModel.BankTransactionModel::id).containsExactly("tx-existing");
        assertThat(remaining.get(0).comment()).isEqualTo("Virement du 15");
    }

    private static BankImportModel withComment(BankImportModel current, String txId, String comment) {
        List<BankImportModel.BankTransactionModel> updated = current.transactions().stream()
                .map(t -> t.id().equals(txId)
                        ? new BankImportModel.BankTransactionModel(t.id(), t.date(), t.label(), t.type(), t.amount(),
                                t.categoryId(), t.splits(), comment)
                        : t)
                .collect(java.util.stream.Collectors.toList());
        return new BankImportModel(current.columnMapping(), current.categories(), current.rules(), updated,
                current.pendingOperations(), current.matchings());
    }
}
