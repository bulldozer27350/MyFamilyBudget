package com.moe.myfamilybudget.application.factory;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

import com.moe.myfamilybudget.domain.bankpointage.model.Account;
import com.moe.myfamilybudget.domain.bankpointage.model.BankImportModel;
import com.moe.myfamilybudget.domain.treasury.model.TresorerieSettingsModel;

/**
 * Calcule le solde cumulé de tous les comptes courants à une date donnée (CPT-20D-1,
 * back/doc/architecture/35-backlog-comptes-courants-multiples.md, section 3.7), fondation du
 * remplacement du solde pivot global — porté jusqu'ici par {@code TresorerieSettingsModel}
 * (dépôt {@code myfamilybudget-domain-treasury}, lui-même inchangé par ce chantier, CPT-20A) —
 * par le cumul des soldes par compte (CPT-20B/CPT-20C, dépôt {@code myfamilybudget-domain-bank-
 * pointage}).
 *
 * <p>Branchée sur la Trésorerie et la Vue d'ensemble (CPT-20D-2, voir {@link #consolidate}) ; le
 * Patrimoine lit encore les réglages globaux jusqu'à CPT-20D-3.
 *
 * <p>Pure, sans accès I/O : les transactions de chaque compte sont fournies par l'appelant
 * ({@code transactionsByAccount}), qui réalise la ou les lectures nécessaires (typiquement
 * {@code BankReader#findTransactionsByAccount} par compte, CPT-10).
 */
public final class AccountBalanceAggregator {

    /** Identifiant fixe du « Compte principal » créé par la migration (CPT-02). */
    private static final String MAIN_ACCOUNT_ID = "compte-principal";

    private AccountBalanceAggregator() {
    }

    /**
     * Cumul retenu pour la prévision et la planification.
     *
     * @param balance   somme des soldes de tous les comptes à l'instant T
     * @param pivotDate date pivot la plus récente des comptes actifs, {@code null} si aucune
     *         (le cumul est alors arrêté à la date du jour)
     */
    public record CumulativeBalance(BigDecimal balance, String pivotDate) {
    }

    /**
     * Point d'entrée des cas d'usage (CPT-20D-2) : cumul des comptes, ou vide s'il faut conserver le
     * calcul historique sur les réglages globaux (aucune perte de données, section 3.7), à savoir :
     * aucun compte n'existe, ou aucun compte n'a de réglage de solde alors que les réglages globaux
     * en portent.
     *
     * <p>Une transaction rattachée à aucun compte connu est comptée sur le « Compte principal », à
     * défaut sur le premier compte actif (même règle de repli que CPT-12B), pour ne disparaître
     * d'aucun solde.
     */
    public static Optional<CumulativeBalance> consolidate(List<Account> accounts, BankImportModel bankImport,
            Function<String, List<BankImportModel.BankTransactionModel>> transactionsByAccount,
            TresorerieSettingsModel globalSettings, String today) {
        if (accounts == null || accounts.isEmpty()) {
            return Optional.empty();
        }
        boolean anyAccountConfigured = accounts.stream().anyMatch(AccountBalanceAggregator::hasBalanceSettings);
        boolean globalConfigured = globalSettings != null && (globalSettings.pivotDate() != null
                || globalSettings.getEffectiveStartBalance().signum() != 0);
        if (!anyAccountConfigured && globalConfigured) {
            return Optional.empty();
        }

        Set<String> attachedIds = new HashSet<>();
        List<List<BankImportModel.BankTransactionModel>> byAccount = new ArrayList<>(accounts.size());
        for (Account account : accounts) {
            List<BankImportModel.BankTransactionModel> read = transactionsByAccount.apply(account.id());
            List<BankImportModel.BankTransactionModel> txs = read != null ? read : List.of();
            txs.forEach(t -> attachedIds.add(t.id()));
            byAccount.add(txs);
        }

        String pivotDate = resolveAsOfDate(accounts, null);
        String asOfDate = pivotDate != null ? pivotDate : today;
        int fallback = fallbackIndex(accounts);
        List<BankImportModel.BankTransactionModel> merged = new ArrayList<>(byAccount.get(fallback));
        if (bankImport != null && bankImport.transactions() != null) {
            bankImport.transactions().stream()
                    .filter(t -> !attachedIds.contains(t.id()))
                    .forEach(merged::add);
        }
        byAccount.set(fallback, merged);

        BigDecimal sum = BigDecimal.ZERO;
        for (int i = 0; i < accounts.size(); i++) {
            sum = sum.add(accountBalance(accounts.get(i), byAccount.get(i), asOfDate));
        }
        return Optional.of(new CumulativeBalance(sum, pivotDate));
    }

    private static boolean hasBalanceSettings(Account account) {
        return account.initialBalance() != null || account.pivotDate() != null
                || account.pivotMode() != null || account.balanceAtPivotDate() != null;
    }

    private static int fallbackIndex(List<Account> accounts) {
        for (int i = 0; i < accounts.size(); i++) {
            if (MAIN_ACCOUNT_ID.equals(accounts.get(i).id())) {
                return i;
            }
        }
        for (int i = 0; i < accounts.size(); i++) {
            if (accounts.get(i).isActif()) {
                return i;
            }
        }
        return 0;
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
