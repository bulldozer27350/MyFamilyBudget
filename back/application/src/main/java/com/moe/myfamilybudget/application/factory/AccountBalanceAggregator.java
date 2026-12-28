package com.moe.myfamilybudget.application.factory;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

import com.moe.myfamilybudget.domain.bankpointage.model.Account;
import com.moe.myfamilybudget.domain.bankpointage.model.BankImportModel;

/**
 * Calcule le solde cumulé de tous les comptes courants à une date donnée (CPT-20D-1,
 * back/doc/architecture/35-backlog-comptes-courants-multiples.md, section 3.7), fondation du
 * remplacement du solde pivot global — porté jusqu'ici par {@code TresorerieSettingsModel}
 * (dépôt {@code myfamilybudget-domain-treasury}, lui-même inchangé par ce chantier, CPT-20A) —
 * par le cumul des soldes par compte (CPT-20B/CPT-20C, dépôt {@code myfamilybudget-domain-bank-
 * pointage}).
 *
 * <p><b>Purement additive, non branchée.</b> {@link com.moe.myfamilybudget.application.factory.
 * TreasuryInputFactory#from} et {@link com.moe.myfamilybudget.application.factory.
 * OverviewInputFactory} continuent, à ce stade, de calculer le solde pivot à partir des réglages
 * globaux de Trésorerie jusqu'au branchement (CPT-20D-2 pour Trésorerie/Vue d'ensemble, CPT-20D-3
 * pour Patrimoine) — même principe que {@code TreasuryInputFactory} elle-même lors de son
 * introduction (RF-400/RF-401).
 *
 * <p>Pure, sans accès I/O : les transactions de chaque compte sont fournies par l'appelant
 * ({@code transactionsByAccount}), qui réalise la ou les lectures nécessaires (typiquement
 * {@code BankReader#findTransactionsByAccount} par compte, CPT-10).
 */
public final class AccountBalanceAggregator {

    private AccountBalanceAggregator() {
    }

    /**
     * Solde d'un compte à la date {@code asOfDateISO} (incluse), section 3.7 :
     * <ul>
     *   <li>mode automatique (ou réglages absents) : solde initial + transactions du compte
     *       jusqu'à {@code asOfDateISO} ;</li>
     *   <li>mode manuel ({@link Account#isPivotManuel()}) avec une date pivot renseignée : solde
     *       à la date pivot + transactions du compte postérieures à cette date, jusqu'à
     *       {@code asOfDateISO}.</li>
     * </ul>
     * Un compte en mode manuel sans date pivot renseignée (incohérence que l'écran de saisie
     * CPT-20C doit empêcher, non revalidée ici) est traité comme en mode automatique, pour ne
     * jamais produire un solde incohérent faute de borne de départ.
     */
    public static BigDecimal accountBalance(Account account,
            List<BankImportModel.BankTransactionModel> transactions, String asOfDateISO) {
        Objects.requireNonNull(account, "account");
        List<BankImportModel.BankTransactionModel> txs = transactions != null ? transactions : List.of();
        if (account.isPivotManuel() && account.pivotDate() != null) {
            BigDecimal base = account.balanceAtPivotDate() != null ? account.balanceAtPivotDate() : BigDecimal.ZERO;
            return base.add(sumBetween(txs, account.pivotDate(), asOfDateISO));
        }
        BigDecimal base = account.initialBalance() != null ? account.initialBalance() : BigDecimal.ZERO;
        return base.add(sumBetween(txs, null, asOfDateISO));
    }

    /**
     * Cumul des soldes de tous les comptes à la date {@code asOfDateISO} (section 3.7) : actifs et
     * clos, un compte soldé y pèse zéro.
     *
     * @param transactionsByAccount lecture des transactions d'un compte donné par son identifiant
     *         ; jamais appelé avec un identifiant inconnu de {@code accounts}
     */
    public static BigDecimal cumulativeBalance(List<Account> accounts,
            Function<String, List<BankImportModel.BankTransactionModel>> transactionsByAccount,
            String asOfDateISO) {
        Objects.requireNonNull(transactionsByAccount, "transactionsByAccount");
        BigDecimal sum = BigDecimal.ZERO;
        for (Account account : accounts != null ? accounts : List.<Account>of()) {
            sum = sum.add(accountBalance(account, transactionsByAccount.apply(account.id()), asOfDateISO));
        }
        return sum;
    }

    /**
     * Date à utiliser pour le cumul (section 3.7) : la date pivot la plus récente parmi les
     * comptes <b>actifs</b> ayant une date pivot renseignée (les comptes clos n'influent pas sur
     * ce choix, même s'ils pèsent dans le cumul), à défaut {@code today}.
     */
    public static String resolveAsOfDate(List<Account> accounts, String today) {
        String latest = null;
        for (Account account : accounts != null ? accounts : List.<Account>of()) {
            if (account.isActif() && account.pivotDate() != null
                    && (latest == null || account.pivotDate().compareTo(latest) > 0)) {
                latest = account.pivotDate();
            }
        }
        return latest != null ? latest : today;
    }

    /** Somme des montants dont la date est strictement postérieure à {@code afterExclusive} (ou
     * sans borne basse si {@code null}) et inférieure ou égale à {@code toInclusive}. */
    private static BigDecimal sumBetween(List<BankImportModel.BankTransactionModel> txs, String afterExclusive,
            String toInclusive) {
        BigDecimal sum = BigDecimal.ZERO;
        for (BankImportModel.BankTransactionModel t : txs) {
            if (t.date() == null || t.date().isBlank()) {
                continue;
            }
            boolean afterLowerBound = afterExclusive == null || t.date().compareTo(afterExclusive) > 0;
            boolean withinUpperBound = toInclusive == null || t.date().compareTo(toInclusive) <= 0;
            if (afterLowerBound && withinUpperBound) {
                sum = sum.add(t.amount() != null ? t.amount() : BigDecimal.ZERO);
            }
        }
        return sum;
    }
}
