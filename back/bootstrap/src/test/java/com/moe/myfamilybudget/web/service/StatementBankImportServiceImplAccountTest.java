package com.moe.myfamilybudget.web.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

import com.moe.myfamilybudget.api.model.ImportBankTransactionsRequestDto;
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
 * CPT-07 (back/doc/architecture/35-backlog-comptes-courants-multiples.md) : {@code accountId} de
 * {@link ImportBankTransactionsRequestDto} — validation du compte cible et rattachement des
 * transactions nouvellement importées. {@link StatementBankImportServiceImplTest#testImportBankTransactions}
 * couvre déjà le cas {@code accountId} absent (comportement antérieur à CPT-07, inchangé).
 */
@DisplayName("StatementBankImportServiceImpl — compte cible de l'import (CPT-07)")
class StatementBankImportServiceImplAccountTest {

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

    private static ImportBankTransactionsRequestDto request(String accountId) {
        ImportBankTransactionsRequestDto request = new ImportBankTransactionsRequestDto();
        request.setColRoles(java.util.List.of("date", "label", "amount"));
        request.setRawRows(java.util.List.of(
                java.util.List.of("15/01/2026", "LECLERC SUPER", "-85.50")
        ));
        request.setMapping(Map.of("dateFormat", "DD/MM/YYYY", "delimiter", ";"));
        request.setAccountId(accountId);
        return request;
    }

    @Test
    @DisplayName("accountId désignant un compte inconnu : 400, rien n'est importé")
    void testUnknownAccountRejected() {
        ResponseEntity<Object> response = service.importBankTransactions(request("inconnu"));

        assertThat(response.getStatusCode().value()).isEqualTo(400);
        assertThat(bankStore.getBankImport().transactions()).isEmpty();
    }

    @Test
    @DisplayName("accountId désignant un compte clos : 400, rien n'est importé")
    void testClosedAccountRejected() {
        Account account = accountStore.create("Compte joint");
        accountStore.close(account.id());

        ResponseEntity<Object> response = service.importBankTransactions(request(account.id()));

        assertThat(response.getStatusCode().value()).isEqualTo(400);
        assertThat(bankStore.getBankImport().transactions()).isEmpty();
    }

    @Test
    @DisplayName("accountId désignant un compte actif : import accepté, transaction rattachée au compte")
    void testActiveAccountAssignsTransactions() {
        Account account = accountStore.create("Compte joint");

        ResponseEntity<Object> response = service.importBankTransactions(request(account.id()));

        assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();
        java.util.List<BankImportModel.BankTransactionModel> transactions = bankStore.getBankImport().transactions();
        assertThat(transactions).hasSize(1);
        assertThat(bankStore.accountIdOf(transactions.get(0).id())).isEqualTo(account.id());
    }

    @Test
    @DisplayName("accountId absent : comportement antérieur à CPT-07, aucun rattachement")
    void testNoAccountIdSkipsAssignment() {
        accountStore.create("Compte joint");

        ResponseEntity<Object> response = service.importBankTransactions(request(null));

        assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();
        java.util.List<BankImportModel.BankTransactionModel> transactions = bankStore.getBankImport().transactions();
        assertThat(transactions).hasSize(1);
        assertThat(bankStore.accountIdOf(transactions.get(0).id())).isNull();
    }

    @Test
    @DisplayName("CPT-12D : la detection de doublon de l'import est scopee au compte cible, pas globale")
    void testDuplicateDetectionScopedToTargetAccount() {
        Account accountA = accountStore.create("Compte A");
        Account accountB = accountStore.create("Compte B");

        ResponseEntity<Object> firstImport = service.importBankTransactions(request(accountA.id()));
        assertThat(firstImport.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(bankStore.getBankImport().transactions()).hasSize(1);

        // Meme ligne (date/libelle/montant identiques) que le premier import, mais vers un AUTRE compte :
        // avant CPT-12D, la detection de doublon globale l'aurait ecartee a tort.
        ResponseEntity<Object> secondImport = service.importBankTransactions(request(accountB.id()));

        assertThat(secondImport.getStatusCode().is2xxSuccessful()).isTrue();
        java.util.List<BankImportModel.BankTransactionModel> transactions = bankStore.getBankImport().transactions();
        assertThat(transactions).hasSize(2);
        long inAccountB = transactions.stream()
                .filter(tx -> accountB.id().equals(bankStore.accountIdOf(tx.id())))
                .count();
        assertThat(inAccountB).isEqualTo(1);
    }

    @Test
    @DisplayName("CPT-12D : un second import identique dans le MEME compte reste ecarte comme doublon")
    void testDuplicateDetectionStillAppliesWithinSameAccount() {
        Account account = accountStore.create("Compte A");

        service.importBankTransactions(request(account.id()));
        ResponseEntity<Object> secondImport = service.importBankTransactions(request(account.id()));

        assertThat(secondImport.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(bankStore.getBankImport().transactions()).hasSize(1);
    }
}
