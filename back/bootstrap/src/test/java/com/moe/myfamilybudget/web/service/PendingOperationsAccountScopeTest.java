package com.moe.myfamilybudget.web.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.moe.myfamilybudget.application.command.BankImportCommandService;
import com.moe.myfamilybudget.application.mapper.PointageMapper;
import com.moe.myfamilybudget.application.mapper.StatementBankImportMapper;
import com.moe.myfamilybudget.application.usecase.DefaultBankPointageUseCase;
import com.moe.myfamilybudget.application.usecase.bankpointage.BankPointageUseCase;
import com.moe.myfamilybudget.domain.bankpointage.core.DefaultBankImportCalculationService;
import com.moe.myfamilybudget.domain.bankpointage.core.DefaultPointageCalculationService;
import com.moe.myfamilybudget.domain.bankpointage.model.Account;
import com.moe.myfamilybudget.domain.bankpointage.model.BankImportModel;
import com.moe.myfamilybudget.domain.bankpointage.port.BankProvisionStore;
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
 * CPT-12C (back/doc/architecture/35-backlog-comptes-courants-multiples.md, section 5) :
 * rapprochement automatique et détection de doublon de l'import CB limités au compte concerné.
 */
@DisplayName("Opérations en attente — rapprochement et import CB par compte (CPT-12C)")
class PendingOperationsAccountScopeTest {

    private InMemoryBankStore bankStore;
    private InMemoryAccountStore accountStore;
    private BankPointageUseCase useCase;

    @BeforeEach
    void setUp() {
        bankStore = new InMemoryBankStore();
        accountStore = new InMemoryAccountStore();
        CacheBackedAppSettings appSettings = new CacheBackedAppSettings();
        InMemoryTreasuryStore treasuryStore = new InMemoryTreasuryStore();
        useCase = new DefaultBankPointageUseCase(
                bankStore, bankStore, treasuryStore,
                new PatrimoinePersistenceAdapter(new InMemoryWealthStore().getDelegate(), treasuryStore.getDelegate()),
                new InMemoryRetirementStore(), new InMemoryTaxStore(), treasuryStore, appSettings, appSettings,
                new BankImportCommandService(bankStore, bankStore, silos -> { }, RecordingTransactionRunner.direct()),
                new DefaultBankImportCalculationService(), new DefaultPointageCalculationService(),
                new StatementBankImportMapper(), new PointageMapper(),
                (BankProvisionStore) null, accountStore);
    }

    @Test
    @DisplayName("Aucun rapprochement entre une opération et une transaction d'un autre compte")
    void testNoMatchAcrossAccounts() {
        Account joint = accountStore.create("Compte joint");
        Account perso = accountStore.create("Compte perso");
        store(List.of(tx("tx1", "-600")), List.of(op("op1", "-600")));
        bankStore.assignAccountToTransactions(List.of("tx1"), perso.id());
        bankStore.assignAccountToPendingOperations(List.of("op1"), joint.id());

        Map<String, Object> result = useCase.reconcilePendingOperations();

        assertThat(result.get("matchCount")).isEqualTo(0);
        assertThat(bankStore.getBankImport().pendingOperations().get(0).linkedTxId()).isNull();
    }

    @Test
    @DisplayName("Même montant sur deux comptes : chaque opération prend la transaction de son compte")
    void testEachOperationMatchesItsOwnAccount() {
        Account joint = accountStore.create("Compte joint");
        Account perso = accountStore.create("Compte perso");
        store(List.of(tx("tx1", "-600"), tx("tx2", "-600")), List.of(op("op1", "-600"), op("op2", "-600")));
        bankStore.assignAccountToTransactions(List.of("tx1"), joint.id());
        bankStore.assignAccountToTransactions(List.of("tx2"), perso.id());
        bankStore.assignAccountToPendingOperations(List.of("op1"), perso.id());
        bankStore.assignAccountToPendingOperations(List.of("op2"), joint.id());

        Map<String, Object> result = useCase.reconcilePendingOperations();

        assertThat(result.get("matchCount")).isEqualTo(2);
        assertThat(bankStore.getBankImport().pendingOperations())
                .extracting(BankImportModel.PendingOperationModel::id,
                        BankImportModel.PendingOperationModel::linkedTxId)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("op1", "tx2"),
                        org.assertj.core.groups.Tuple.tuple("op2", "tx1"));
    }

    @Test
    @DisplayName("Import CB : un doublon d'un autre compte n'empêche pas la création, rattachée au compte visé")
    void testImportDeduplicationIsScopedByAccount() {
        Account joint = accountStore.create("Compte joint");
        Account perso = accountStore.create("Compte perso");

        Map<String, Object> first = importCb(joint.id());
        Map<String, Object> second = importCb(perso.id());
        Map<String, Object> again = importCb(perso.id());

        assertThat(first.get("imported")).isEqualTo(1);
        assertThat(second.get("imported")).isEqualTo(1);
        assertThat(again.get("imported")).isEqualTo(0);
        assertThat(bankStore.findPendingOperationsByAccount(joint.id())).hasSize(1);
        assertThat(bankStore.findPendingOperationsByAccount(perso.id())).hasSize(1);
    }

    @Test
    @DisplayName("Import CB refusé sur un compte clos ou inconnu")
    void testImportRejectedOnClosedOrUnknownAccount() {
        Account joint = accountStore.create("Compte joint");
        accountStore.close(joint.id());

        assertThatThrownBy(() -> importCb(joint.id())).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> importCb("inconnu")).isInstanceOf(IllegalArgumentException.class);
        assertThat(bankStore.getBankImport().pendingOperations()).isEmpty();
    }

    private Map<String, Object> importCb(String accountId) {
        return useCase.importPendingCB(List.of(List.of("15-01-2026", "LECLERC", "-85,50")),
                List.of("date", "label", "amount"), "DD-MM-YYYY", false, accountId);
    }

    private void store(List<BankImportModel.BankTransactionModel> txs,
            List<BankImportModel.PendingOperationModel> ops) {
        bankStore.updateBankImport(new BankImportModel(null, List.of(), List.of(), txs, ops, List.of()));
    }

    private static BankImportModel.BankTransactionModel tx(String id, String amount) {
        return new BankImportModel.BankTransactionModel(
                id, "2026-01-21", "PRLV LOYER", "debit", new BigDecimal(amount), "");
    }

    private static BankImportModel.PendingOperationModel op(String id, String amount) {
        return new BankImportModel.PendingOperationModel(id, "2026-01-20", "2026-01-20", "cheque", "", "Loyer",
                new BigDecimal(amount), "", "pending", null, null, "", List.of());
    }
}
