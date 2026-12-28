package com.moe.myfamilybudget.application.snapshot;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.moe.myfamilybudget.api.model.BudgetDataDto;
import com.moe.myfamilybudget.application.mapper.OverviewMapper;
import com.moe.myfamilybudget.application.port.SiloMutationLock;
import com.moe.myfamilybudget.application.settings.ObjectifsSettingsService;
import com.moe.myfamilybudget.domain.bankpointage.port.AccountStore;
import com.moe.myfamilybudget.domain.bankpointage.port.BankReader;
import com.moe.myfamilybudget.domain.bankpointage.port.BankSnapshotWriter;
import com.moe.myfamilybudget.domain.bankpointage.port.BankWriter;
import com.moe.myfamilybudget.domain.credit.port.LoanReader;
import com.moe.myfamilybudget.domain.credit.port.LoanSnapshotWriter;
import com.moe.myfamilybudget.domain.goals.port.GoalReader;
import com.moe.myfamilybudget.domain.goals.port.GoalSnapshotWriter;
import com.moe.myfamilybudget.domain.retirement.port.RetirementReader;
import com.moe.myfamilybudget.domain.retirement.port.RetirementSnapshotWriter;
import com.moe.myfamilybudget.domain.tax.port.TaxReader;
import com.moe.myfamilybudget.domain.tax.port.TaxSnapshotWriter;
import com.moe.myfamilybudget.domain.treasury.port.TresorerieSnapshotWriter;
import com.moe.myfamilybudget.domain.wealth.port.PatrimoineReader;
import com.moe.myfamilybudget.domain.wealth.port.PatrimoineSnapshotWriter;
import com.moe.myfamilybudget.server.internal.testsupport.RecordingTransactionRunner;
import com.moe.myfamilybudget.domain.treasury.port.BudgetReader;
import com.moe.myfamilybudget.domain.settings.port.EconomicAssumptionsSnapshotWriter;
import com.moe.myfamilybudget.domain.settings.port.SimulationSettingsSnapshotWriter;
import com.moe.myfamilybudget.domain.retirement.port.RetirementSettingsReader;
import com.moe.myfamilybudget.domain.tax.port.TaxSettingsReader;
import com.moe.myfamilybudget.domain.treasury.port.TresorerieSettingsReader;
import com.moe.myfamilybudget.domain.settings.port.SimulationSettingsReader;
import com.moe.myfamilybudget.domain.settings.port.EconomicAssumptionsReader;

/** SILO-205 : import et reset s'exécutent dans la transaction ouverte par le port, verrou compris. */
@DisplayName("SILO-205 -- GlobalBudgetSnapshotService via TransactionRunner")
class GlobalBudgetSnapshotTransactionTest {

    private RecordingTransactionRunner runner;
    private List<Boolean> lockCalledInTransaction;
    private List<Boolean> writerCalledInTransaction;
    private GlobalBudgetSnapshotService service;

    @BeforeEach
    void setUp() {
        runner = RecordingTransactionRunner.direct();
        lockCalledInTransaction = new ArrayList<>();
        writerCalledInTransaction = new ArrayList<>();

        SiloMutationLock lock = mock(SiloMutationLock.class);
        doAnswer(invocation -> {
            lockCalledInTransaction.add(runner.isActive());
            return null;
        }).when(lock).lockForCurrentTransaction(any());
        BankSnapshotWriter bank = mock(BankSnapshotWriter.class);
        doAnswer(invocation -> {
            writerCalledInTransaction.add(runner.isActive());
            return null;
        }).when(bank).reset();
        doAnswer(invocation -> {
            writerCalledInTransaction.add(runner.isActive());
            return null;
        }).when(bank).replace(any());

        service = new GlobalBudgetSnapshotService(lock, new OverviewMapper(), mock(ObjectifsSettingsService.class),
                mock(RetirementSettingsReader.class), mock(TaxSettingsReader.class), mock(TresorerieSettingsReader.class),
                mock(SimulationSettingsReader.class), mock(EconomicAssumptionsReader.class),
                mock(BudgetReader.class), mock(PatrimoineReader.class),
                mock(RetirementReader.class), mock(TaxReader.class), mock(BankReader.class),
                mock(AccountStore.class),
                mock(LoanReader.class), mock(GoalReader.class), mock(RetirementSnapshotWriter.class),
                mock(TaxSnapshotWriter.class), mock(TresorerieSnapshotWriter.class),
                mock(SimulationSettingsSnapshotWriter.class), mock(EconomicAssumptionsSnapshotWriter.class),
                mock(PatrimoineSnapshotWriter.class), mock(LoanSnapshotWriter.class), mock(GoalSnapshotWriter.class),
                bank, mock(BankWriter.class), runner);
    }

    @Test
    @DisplayName("importSnapshot : verrou et écritures dans la transaction")
    void importRunsInsideTheTransaction() {
        service.importSnapshot(new BudgetDataDto());

        assertThat(runner.calls()).isEqualTo(1);
        assertThat(lockCalledInTransaction).containsExactly(true);
        assertThat(writerCalledInTransaction).containsExactly(true);
    }

    @Test
    @DisplayName("importSnapshot avec un corps null : ouvre la transaction, n'écrit rien")
    void importWithNullBodyWritesNothing() {
        service.importSnapshot(null);

        assertThat(runner.calls()).isEqualTo(1);
        assertThat(lockCalledInTransaction).isEmpty();
        assertThat(writerCalledInTransaction).isEmpty();
    }

    @Test
    @DisplayName("reset : verrou et écritures dans la transaction")
    void resetRunsInsideTheTransaction() {
        service.reset();

        assertThat(runner.calls()).isEqualTo(1);
        assertThat(lockCalledInTransaction).containsExactly(true);
        assertThat(writerCalledInTransaction).containsExactly(true);
    }
}
