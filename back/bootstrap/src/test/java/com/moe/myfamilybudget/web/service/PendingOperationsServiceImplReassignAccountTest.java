package com.moe.myfamilybudget.web.service;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

import com.moe.myfamilybudget.api.model.ChangePendingOperationAccountRequestDto;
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
 * CPT-11C (back/doc/architecture/35-backlog-comptes-courants-multiples.md, section 3.5) : réaffectation
 * d'une opération en attente vers un autre compte (backend seul, sans IHM), même gabarit que
 * {@link StatementBankImportServiceImplMoveTest} (CPT-10) côté transactions.
 */
@DisplayName("PendingOperationsServiceImpl — changement de compte cible d'une opération en attente (CPT-11C)")
class PendingOperationsServiceImplReassignAccountTest {

    private InMemoryBankStore bankStore;
    private InMemoryAccountStore accountStore;
    private PendingOperationsServiceImpl service;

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
        service = new PendingOperationsServiceImpl(bankPointageUseCase);
    }

    private void seedPendingOperation(String id) {
        BankImportModel current = bankStore.getBankImport();
        List<BankImportModel.PendingOperationModel> ops = new java.util.ArrayList<>(current.pendingOperations());
        ops.add(new BankImportModel.PendingOperationModel(
                id, "2026-01-15", "2026-01-15", "cheque", "", "Loyer",
                new BigDecimal("-650.00"), "", "pending", null, null, "", List.of()));
        bankStore.replace(new BankImportModel(current.columnMapping(), current.categories(), current.rules(),
                current.transactions(), ops, current.matchings()));
    }

    private ResponseEntity<Void> reassign(List<String> ids, String targetAccountId) {
        ChangePendingOperationAccountRequestDto dto = new ChangePendingOperationAccountRequestDto();
        dto.setPendingOperationIds(ids);
        dto.setTargetAccountId(targetAccountId);
        return service.changePendingOperationAccount(dto);
    }

    @Test
    @DisplayName("compte de destination inconnu : 400, rien n'est réaffecté")
    void testUnknownTargetAccountRejected() {
        seedPendingOperation("op1");

        ResponseEntity<Void> response = reassign(List.of("op1"), "inconnu");

        assertThat(response.getStatusCode().value()).isEqualTo(400);
        assertThat(bankStore.pendingOperationAccountIdOf("op1")).isNull();
    }

    @Test
    @DisplayName("compte de destination absent : 400")
    void testBlankTargetAccountRejected() {
        seedPendingOperation("op1");

        ResponseEntity<Void> response = reassign(List.of("op1"), "");

        assertThat(response.getStatusCode().value()).isEqualTo(400);
    }

    @Test
    @DisplayName("compte de destination connu : réaffectation, aucune détection de doublon")
    void testReassignToKnownAccount() {
        Account target = accountStore.create("Compte joint");
        seedPendingOperation("op1");

        ResponseEntity<Void> response = reassign(List.of("op1"), target.id());

        assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(bankStore.pendingOperationAccountIdOf("op1")).isEqualTo(target.id());
        // Une seule opération : aucune suppression, aucun merge, contrairement à CPT-10 côté transactions.
        assertThat(bankStore.getBankImport().pendingOperations()).hasSize(1);
    }

    @Test
    @DisplayName("réaffectation vers un compte clos : autorisée, pas de blocage serveur (correction, pas un import)")
    void testReassignToClosedAccountAllowed() {
        Account target = accountStore.create("Ancien compte");
        accountStore.close(target.id());
        seedPendingOperation("op1");

        ResponseEntity<Void> response = reassign(List.of("op1"), target.id());

        assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(bankStore.pendingOperationAccountIdOf("op1")).isEqualTo(target.id());
    }

    @Test
    @DisplayName("identifiants absents de l'import courant : ignorés silencieusement")
    void testUnknownPendingOperationIdsIgnored() {
        Account target = accountStore.create("Compte joint");

        ResponseEntity<Void> response = reassign(List.of("op-inconnue"), target.id());

        assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(bankStore.pendingOperationAccountIdOf("op-inconnue")).isNull();
    }
}
