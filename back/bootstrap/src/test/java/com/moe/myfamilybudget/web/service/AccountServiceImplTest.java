package com.moe.myfamilybudget.web.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import com.moe.myfamilybudget.api.model.AccountDto;
import com.moe.myfamilybudget.api.model.CreateAccountRequestDto;
import com.moe.myfamilybudget.api.model.RenameAccountRequestDto;
import com.moe.myfamilybudget.application.command.BankImportCommandService;
import com.moe.myfamilybudget.application.mapper.PointageMapper;
import com.moe.myfamilybudget.application.mapper.StatementBankImportMapper;
import com.moe.myfamilybudget.application.usecase.DefaultBankPointageUseCase;
import com.moe.myfamilybudget.application.usecase.bankpointage.BankPointageUseCase;
import com.moe.myfamilybudget.domain.bankpointage.port.BankProvisionStore;
import com.moe.myfamilybudget.domain.bankpointage.core.DefaultBankImportCalculationService;
import com.moe.myfamilybudget.domain.bankpointage.core.DefaultPointageCalculationService;
import com.moe.myfamilybudget.domain.bankpointage.model.Account;
import com.moe.myfamilybudget.server.internal.adapter.PatrimoinePersistenceAdapter;
import com.moe.myfamilybudget.server.internal.testsupport.CacheBackedAppSettings;
import com.moe.myfamilybudget.server.internal.testsupport.InMemoryAccountStore;
import com.moe.myfamilybudget.server.internal.testsupport.InMemoryBankStore;
import com.moe.myfamilybudget.server.internal.testsupport.InMemoryRetirementStore;
import com.moe.myfamilybudget.server.internal.testsupport.InMemoryTaxStore;
import com.moe.myfamilybudget.server.internal.testsupport.InMemoryTreasuryStore;
import com.moe.myfamilybudget.server.internal.testsupport.InMemoryWealthStore;
import com.moe.myfamilybudget.server.internal.testsupport.RecordingTransactionRunner;

@DisplayName("AccountServiceImpl OpenAPI Controller Unit Tests (CPT-04)")
class AccountServiceImplTest {

    private AccountServiceImpl service;

    @BeforeEach
    void setUp() {
        InMemoryBankStore bankStore = new InMemoryBankStore();
        InMemoryTreasuryStore treasuryStore = new InMemoryTreasuryStore();
        CacheBackedAppSettings appSettings = new CacheBackedAppSettings();
        BankPointageUseCase bankPointageUseCase = new DefaultBankPointageUseCase(
                bankStore, bankStore, treasuryStore,
                new PatrimoinePersistenceAdapter(new InMemoryWealthStore().getDelegate(), treasuryStore.getDelegate()),
                new InMemoryRetirementStore(), new InMemoryTaxStore(), treasuryStore, appSettings, appSettings,
                new BankImportCommandService(bankStore, bankStore, silos -> { }, RecordingTransactionRunner.direct()),
                new DefaultBankImportCalculationService(), new DefaultPointageCalculationService(),
                new StatementBankImportMapper(), new PointageMapper(),
                (BankProvisionStore) null, new InMemoryAccountStore());
        service = new AccountServiceImpl(bankPointageUseCase);
    }

    @Test
    @DisplayName("getAccounts retourne 200 avec la liste vide au départ")
    void testGetAccountsEmpty() {
        ResponseEntity<List<AccountDto>> response = service.getAccounts();

        assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(response.getBody()).isEmpty();
    }

    @Test
    @DisplayName("createAccount crée un compte actif et le retourne (201)")
    void testCreateAccount() {
        CreateAccountRequestDto body = new CreateAccountRequestDto();
        body.setLabel("Compte principal");

        ResponseEntity<AccountDto> response = service.createAccount(body);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        AccountDto created = response.getBody();
        assertThat(created).isNotNull();
        assertThat(created.getLabel()).isEqualTo("Compte principal");
        assertThat(created.getStatus().getValue()).isEqualTo(Account.STATUS_ACTIF);
        assertThat(service.getAccounts().getBody()).hasSize(1);
    }

    @Test
    @DisplayName("createAccount retourne 400 si le libellé est vide")
    void testCreateAccountBlankLabel() {
        CreateAccountRequestDto body = new CreateAccountRequestDto();
        body.setLabel("  ");

        ResponseEntity<AccountDto> response = service.createAccount(body);

        assertThat(response.getStatusCode().is4xxClientError()).isTrue();
    }

    @Test
    @DisplayName("renameAccount, closeAccount puis reopenAccount se répercutent sur getAccounts")
    void testRenameCloseReopen() {
        String accountId = service.createAccount(labelDto("Livret A")).getBody().getId();

        ResponseEntity<Void> renameResponse = service.renameAccount(accountId, labelRename("Livret A2"));
        assertThat(renameResponse.getStatusCode().is2xxSuccessful()).isTrue();

        ResponseEntity<Void> closeResponse = service.closeAccount(accountId);
        assertThat(closeResponse.getStatusCode().is2xxSuccessful()).isTrue();

        AccountDto afterClose = service.getAccounts().getBody().get(0);
        assertThat(afterClose.getLabel()).isEqualTo("Livret A2");
        assertThat(afterClose.getStatus().getValue()).isEqualTo(Account.STATUS_CLOS);

        ResponseEntity<Void> reopenResponse = service.reopenAccount(accountId);
        assertThat(reopenResponse.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(service.getAccounts().getBody().get(0).getStatus().getValue()).isEqualTo(Account.STATUS_ACTIF);
    }

    @Test
    @DisplayName("renameAccount/closeAccount/reopenAccount retournent 404 pour un compte inconnu")
    void testUnknownAccountReturns404() {
        assertThat(service.renameAccount("inconnu", labelRename("x")).getStatusCode().value()).isEqualTo(404);
        assertThat(service.closeAccount("inconnu").getStatusCode().value()).isEqualTo(404);
        assertThat(service.reopenAccount("inconnu").getStatusCode().value()).isEqualTo(404);
    }

    @Test
    @DisplayName("CPT-22 : clôturer le dernier compte actif en crée un nouveau automatiquement")
    void testCloseLastActiveAccountCreatesNewOne() {
        String accountId = service.createAccount(labelDto("Livret A")).getBody().getId();

        ResponseEntity<Void> closeResponse = service.closeAccount(accountId);
        assertThat(closeResponse.getStatusCode().is2xxSuccessful()).isTrue();

        List<AccountDto> accounts = service.getAccounts().getBody();
        assertThat(accounts).hasSize(2);
        assertThat(accounts.stream().filter(a -> a.getId().equals(accountId)).findFirst().orElseThrow().getStatus()
                .getValue()).isEqualTo(Account.STATUS_CLOS);
        AccountDto autoCreated = accounts.stream().filter(a -> !a.getId().equals(accountId)).findFirst().orElseThrow();
        assertThat(autoCreated.getStatus().getValue()).isEqualTo(Account.STATUS_ACTIF);
        assertThat(autoCreated.getLabel()).isEqualTo("Nouveau compte courant");
    }

    @Test
    @DisplayName("CPT-22 : clôturer un compte alors qu'un autre reste actif n'en crée aucun nouveau")
    void testCloseAccountKeepsOthersUntouchedWhenAnotherStaysActive() {
        String toClose = service.createAccount(labelDto("Livret A")).getBody().getId();
        service.createAccount(labelDto("Compte joint"));

        service.closeAccount(toClose);

        assertThat(service.getAccounts().getBody()).hasSize(2);
    }

    private CreateAccountRequestDto labelDto(String label) {
        CreateAccountRequestDto dto = new CreateAccountRequestDto();
        dto.setLabel(label);
        return dto;
    }

    private RenameAccountRequestDto labelRename(String label) {
        RenameAccountRequestDto dto = new RenameAccountRequestDto();
        dto.setLabel(label);
        return dto;
    }
}
