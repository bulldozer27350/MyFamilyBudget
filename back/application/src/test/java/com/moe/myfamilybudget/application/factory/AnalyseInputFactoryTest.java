package com.moe.myfamilybudget.application.factory;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.moe.myfamilybudget.domain.analysis.calculation.AnalyseInput;
import com.moe.myfamilybudget.domain.analysis.calculation.AnalysisProvision;
import com.moe.myfamilybudget.domain.bankpointage.model.BankImportModel;
import com.moe.myfamilybudget.domain.bankpointage.port.BankProvisionStore;

/**
 * Non-regression du correctif du 2026-11-29 : {@link AnalyseInputFactory} doit reporter dans
 * {@link AnalyseInput#provisions()} les etats de provisionnement poses depuis la vue Pointage
 * (cf. {@link BankProvisionStore}), que l'onglet Analyse &gt; Provisions affichait jusqu'ici
 * toujours comme "non provisionne" faute de les lire.
 */
class AnalyseInputFactoryTest {

    private static final BankImportModel EMPTY_BANK_IMPORT = new BankImportModel(List.of(), List.of(), List.of());
    private static final PointageInputFactory.Sources EMPTY_SOURCES =
            new PointageInputFactory.Sources(List.of(), List.of(), List.of(), BigDecimal.ZERO);
    private static final LocalDate TODAY = LocalDate.of(2026, 11, 29);

    @Test
    void includesProvisionsRecordedInTheBankProvisionStore() {
        BankProvisionStore store = fakeStore(List.of(
                new BankProvisionStore.BankProvisionItem("2026-11", "charge-taxe-fonciere", true),
                new BankProvisionStore.BankProvisionItem("2026-10", "charge-assurance-auto", false)));

        AnalyseInputFactory factory = new AnalyseInputFactory(store);

        AnalyseInput input = factory.from(EMPTY_BANK_IMPORT, EMPTY_SOURCES, 1, TODAY);

        assertThat(input.provisions()).containsExactlyInAnyOrder(
                new AnalysisProvision("2026-11", "charge-taxe-fonciere", true),
                new AnalysisProvision("2026-10", "charge-assurance-auto", false));
    }

    @Test
    void returnsNoProvisionsWhenNoStoreIsConfigured() {
        AnalyseInputFactory factory = new AnalyseInputFactory();

        AnalyseInput input = factory.from(EMPTY_BANK_IMPORT, EMPTY_SOURCES, 1, TODAY);

        assertThat(input.provisions()).isEmpty();
    }

    @Test
    void returnsNoProvisionsWhenTheStoreHasNoneRecorded() {
        AnalyseInputFactory factory = new AnalyseInputFactory(fakeStore(List.of()));

        AnalyseInput input = factory.from(EMPTY_BANK_IMPORT, EMPTY_SOURCES, 1, TODAY);

        assertThat(input.provisions()).isEmpty();
    }

    private static BankProvisionStore fakeStore(List<BankProvisionStore.BankProvisionItem> items) {
        return new BankProvisionStore() {
            @Override
            public Set<String> getProvisionedLineIds(String monthISO) {
                return Set.of();
            }

            @Override
            public boolean isProvisioned(String monthISO, String budgetLineId) {
                return false;
            }

            @Override
            public boolean toggleProvision(String monthISO, String budgetLineId) {
                return false;
            }

            @Override
            public void setProvision(String monthISO, String budgetLineId, boolean provisioned) {
                // non utilise par ce test
            }

            @Override
            public List<BankProvisionItem> getAllProvisions() {
                return items;
            }
        };
    }
}
