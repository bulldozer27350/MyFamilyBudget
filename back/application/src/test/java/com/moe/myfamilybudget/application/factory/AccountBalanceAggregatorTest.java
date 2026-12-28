package com.moe.myfamilybudget.application.factory;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.moe.myfamilybudget.domain.bankpointage.model.Account;
import com.moe.myfamilybudget.domain.bankpointage.model.BankImportModel;
import com.moe.myfamilybudget.domain.treasury.model.TresorerieSettingsModel;

/**
 * CPT-20D-1 (back/doc/architecture/35-backlog-comptes-courants-multiples.md, section 3.7) :
 * calcul du solde par compte et du cumul ; CPT-20D-2 : {@link AccountBalanceAggregator#consolidate}
 * et son repli sur les réglages globaux.
 */
class AccountBalanceAggregatorTest {

    @Test
    void accountBalance_modeAuto_additionneLeSoldeInitialEtLesTransactionsJusquaLaDate() {
        Account compte = new Account("cpt-1", "Compte principal", Account.STATUS_ACTIF,
                new BigDecimal("100.00"), null, Account.PIVOT_MODE_AUTO, null);
        List<BankImportModel.BankTransactionModel> transactions = List.of(
                new BankImportModel.BankTransactionModel("t1", "2026-01-10", "Salaire", new BigDecimal("1000.00")),
                new BankImportModel.BankTransactionModel("t2", "2026-02-05", "Loyer", new BigDecimal("-500.00")),
                new BankImportModel.BankTransactionModel("t3", "2026-03-01", "Hors période", new BigDecimal("999.00")));

        BigDecimal solde = AccountBalanceAggregator.accountBalance(compte, transactions, "2026-02-28");

        assertThat(solde).isEqualByComparingTo("600.00");
    }

    @Test
    void accountBalance_modeManuel_ignoreLesTransactionsAnterieuresOuEgalesALaDatePivot() {
        Account compte = new Account("cpt-1", "Compte principal", Account.STATUS_ACTIF,
                new BigDecimal("999999.00"), "2026-02-01", Account.PIVOT_MODE_MANUAL, new BigDecimal("200.00"));
        List<BankImportModel.BankTransactionModel> transactions = List.of(
                new BankImportModel.BankTransactionModel("t1", "2026-01-15", "Avant pivot", new BigDecimal("1000.00")),
                new BankImportModel.BankTransactionModel("t2", "2026-02-01", "Le jour meme du pivot", new BigDecimal("1000.00")),
                new BankImportModel.BankTransactionModel("t3", "2026-02-10", "Apres pivot", new BigDecimal("50.00")));

        BigDecimal solde = AccountBalanceAggregator.accountBalance(compte, transactions, "2026-02-28");

        assertThat(solde).isEqualByComparingTo("250.00");
    }

    @Test
    void accountBalance_reglagesAbsents_traiteCommeAutoAvecSoldeInitialNul() {
        Account compte = new Account("cpt-1", "Compte principal", Account.STATUS_ACTIF);

        BigDecimal solde = AccountBalanceAggregator.accountBalance(compte,
                List.of(new BankImportModel.BankTransactionModel("t1", "2026-01-10", "Salaire", new BigDecimal("1000.00"))),
                "2026-01-31");

        assertThat(solde).isEqualByComparingTo("1000.00");
    }

    @Test
    void accountBalance_modeManuelSansDatePivot_estTraiteCommeAuto() {
        Account incoherent = new Account("cpt-1", "Compte principal", Account.STATUS_ACTIF,
                new BigDecimal("50.00"), null, Account.PIVOT_MODE_MANUAL, new BigDecimal("999999.00"));

        BigDecimal solde = AccountBalanceAggregator.accountBalance(incoherent,
                List.of(new BankImportModel.BankTransactionModel("t1", "2026-01-10", "Salaire", new BigDecimal("10.00"))),
                "2026-01-31");

        assertThat(solde).isEqualByComparingTo("60.00");
    }

    @Test
    void cumulativeBalance_sommeLesSoldesDeTousLesComptesActifsEtClos() {
        Account principal = new Account("cpt-1", "Compte principal", Account.STATUS_ACTIF,
                new BigDecimal("100.00"), null, Account.PIVOT_MODE_AUTO, null);
        Account livretClos = new Account("cpt-2", "Livret clos", Account.STATUS_CLOS,
                new BigDecimal("300.00"), null, Account.PIVOT_MODE_AUTO, null);
        Map<String, List<BankImportModel.BankTransactionModel>> parCompte = Map.of(
                "cpt-1", List.of(new BankImportModel.BankTransactionModel("t1", "2026-01-10", "Salaire", new BigDecimal("50.00"))),
                "cpt-2", List.of());

        BigDecimal cumul = AccountBalanceAggregator.cumulativeBalance(
                List.of(principal, livretClos), id -> parCompte.getOrDefault(id, List.of()), "2026-01-31");

        assertThat(cumul).isEqualByComparingTo("450.00");
    }

    @Test
    void resolveAsOfDate_retientLaDatePivotLaPlusRecenteParmiLesComptesActifs() {
        Account actifSansPivot = new Account("cpt-1", "Sans pivot", Account.STATUS_ACTIF,
                null, null, Account.PIVOT_MODE_AUTO, null);
        Account actifAncien = new Account("cpt-2", "Pivot ancien", Account.STATUS_ACTIF,
                null, "2026-01-01", Account.PIVOT_MODE_AUTO, null);
        Account actifRecent = new Account("cpt-3", "Pivot recent", Account.STATUS_ACTIF,
                null, "2026-03-15", Account.PIVOT_MODE_AUTO, null);
        Account closPlusRecentIgnore = new Account("cpt-4", "Clos", Account.STATUS_CLOS,
                null, "2026-06-01", Account.PIVOT_MODE_AUTO, null);

        String asOfDate = AccountBalanceAggregator.resolveAsOfDate(
                List.of(actifSansPivot, actifAncien, actifRecent, closPlusRecentIgnore), "2026-12-28");

        assertThat(asOfDate).isEqualTo("2026-03-15");
    }

    @Test
    void resolveAsOfDate_aDefautDeDatePivotSurUnCompteActif_retourneToday() {
        Account actifSansPivot = new Account("cpt-1", "Sans pivot", Account.STATUS_ACTIF,
                null, null, Account.PIVOT_MODE_AUTO, null);

        String asOfDate = AccountBalanceAggregator.resolveAsOfDate(List.of(actifSansPivot), "2026-12-28");

        assertThat(asOfDate).isEqualTo("2026-12-28");
    }

    private static final TresorerieSettingsModel REGLAGES_GLOBAUX =
            new TresorerieSettingsModel("2026-01-31", "manual", new BigDecimal("777"), null, null, null, null);

    private static BankImportModel releve(BankImportModel.BankTransactionModel... txs) {
        return new BankImportModel(null, List.of(), List.of(), List.of(txs), List.of(), List.of());
    }

    @Test
    void consolidate_sansCompte_conserveLeCalculGlobal() {
        assertThat(AccountBalanceAggregator.consolidate(List.of(), null, id -> List.of(),
                REGLAGES_GLOBAUX, "2026-12-28")).isEmpty();
    }

    @Test
    void consolidate_comptesSansReglageMaisReglagesGlobaux_conserveLeCalculGlobal() {
        Account nonRenseigne = new Account("compte-principal", "Principal", Account.STATUS_ACTIF,
                null, null, null, null);

        assertThat(AccountBalanceAggregator.consolidate(List.of(nonRenseigne), null, id -> List.of(),
                REGLAGES_GLOBAUX, "2026-12-28")).isEmpty();
    }

    @Test
    void consolidate_compteLesTransactionsOrphelinesSurLeComptePrincipal() {
        Account joint = new Account("joint", "Joint", Account.STATUS_ACTIF,
                null, "2026-03-01", Account.PIVOT_MODE_MANUAL, new BigDecimal("100"));
        Account principal = new Account("compte-principal", "Principal", Account.STATUS_ACTIF,
                new BigDecimal("10"), null, Account.PIVOT_MODE_AUTO, null);
        BankImportModel.BankTransactionModel rattachee =
                new BankImportModel.BankTransactionModel("t1", "2026-02-01", "A", new BigDecimal("5"));
        BankImportModel.BankTransactionModel orpheline =
                new BankImportModel.BankTransactionModel("t2", "2026-02-02", "B", new BigDecimal("7"));

        AccountBalanceAggregator.CumulativeBalance cumul = AccountBalanceAggregator.consolidate(
                List.of(joint, principal), releve(rattachee, orpheline),
                id -> "compte-principal".equals(id) ? List.of(rattachee) : List.of(),
                REGLAGES_GLOBAUX, "2026-12-28").orElseThrow();

        assertThat(cumul.balance()).isEqualByComparingTo("122");
        assertThat(cumul.pivotDate()).isEqualTo("2026-03-01");
    }
}
