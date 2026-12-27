package com.moe.myfamilybudget.web.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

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

/**
 * CPT-12A (back/doc/architecture/35-backlog-comptes-courants-multiples.md, section 5) : {@code
 * accountId} exposé en lecture seule par {@code GET /bank-import} sur chaque transaction et
 * opération en attente, calculé à partir de {@code AccountStore#findAll} et de {@code
 * BankReader#findTransactionsByAccount}/{@code findPendingOperationsByAccount} (CPT-10/CPT-11A).
 * Aucun changement du modèle de domaine {@link BankImportModel} : le rattachement au compte reste
 * porté par la seule table en mémoire de {@link InMemoryBankStore} (équivalent de la colonne
 * {@code account_id} côté réel), comme pour {@code accountIdOf}/CPT-07.
 */
@DisplayName("StatementBankImportServiceImpl — accountId en lecture sur GET /bank-import (CPT-12A)")
class StatementBankImportServiceImplAccountIdExposureTest {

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

    @SuppressWarnings("unchecked")
    @Test
    @DisplayName("Transaction et opération en attente rattachées à un compte : accountId exposé")
    void testAccountIdExposedWhenAssigned() {
        Account account = accountStore.create("Compte joint");
        BankImportModel.BankTransactionModel tx = new BankImportModel.BankTransactionModel(
                "tx1", "2026-01-15", "LECLERC SUPER", "debit", new BigDecimal("-85.50"), "");
        BankImportModel.PendingOperationModel op = new BankImportModel.PendingOperationModel(
                "op1", "2026-01-20", "2026-01-20", "cheque", "", "Loyer", new BigDecimal("-600"), "",
                "pending", null, null, "", List.of());
        bankStore.updateBankImport(
                new BankImportModel(List.of(), List.of(), List.of(), List.of(tx), List.of(op), List.of()));
        bankStore.assignAccountToTransactions(List.of("tx1"), account.id());
        bankStore.assignAccountToPendingOperations(List.of("op1"), account.id());

        ResponseEntity<Object> response = service.getBankImport();

        Map<String, Object> body = (Map<String, Object>) response.getBody();
        List<Map<String, Object>> transactions = (List<Map<String, Object>>) body.get("transactions");
        List<Map<String, Object>> pendingOperations = (List<Map<String, Object>>) body.get("pendingOperations");
        assertThat(transactions).hasSize(1);
        assertThat(transactions.get(0).get("accountId")).isEqualTo(account.id());
        assertThat(pendingOperations).hasSize(1);
        assertThat(pendingOperations.get(0).get("accountId")).isEqualTo(account.id());
    }

    @SuppressWarnings("unchecked")
    @Test
    @DisplayName("Transaction non rattachée à un compte : accountId absent de la réponse")
    void testAccountIdAbsentWhenUnassigned() {
        accountStore.create("Compte joint");
        BankImportModel.BankTransactionModel tx = new BankImportModel.BankTransactionModel(
                "tx1", "2026-01-15", "LECLERC SUPER", "debit", new BigDecimal("-85.50"), "");
        bankStore.updateBankImport(
                new BankImportModel(List.of(), List.of(), List.of(), List.of(tx), List.of(), List.of()));

        ResponseEntity<Object> response = service.getBankImport();

        Map<String, Object> body = (Map<String, Object>) response.getBody();
        List<Map<String, Object>> transactions = (List<Map<String, Object>>) body.get("transactions");
        assertThat(transactions).hasSize(1);
        assertThat(transactions.get(0)).doesNotContainKey("accountId");
    }
}
