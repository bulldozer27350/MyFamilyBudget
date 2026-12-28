package com.moe.myfamilybudget.application.factory;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import com.moe.myfamilybudget.domain.notifications.calculation.BalanceFloorInput;
import com.moe.myfamilybudget.domain.notifications.calculation.DebitThresholdInput;
import com.moe.myfamilybudget.domain.notifications.calculation.ObjectifReachableInput;
import com.moe.myfamilybudget.domain.notifications.calculation.PeriodicExpenseDueInput;
import com.moe.myfamilybudget.domain.notifications.calculation.PlacementBalanceSnapshot;
import com.moe.myfamilybudget.domain.bankpointage.model.BankImportModel;
import com.moe.myfamilybudget.domain.bankpointage.model.BankImportModel.BankTransactionModel;
import com.moe.myfamilybudget.domain.bankpointage.model.BankImportModel.PendingOperationModel;
import com.moe.myfamilybudget.domain.goals.model.ObjectifAllocationModel;
import com.moe.myfamilybudget.domain.goals.model.ObjectifModel;
import com.moe.myfamilybudget.domain.treasury.model.ChargeModel;
import com.moe.myfamilybudget.domain.wealth.model.PlacementModel;

/**
 * Construit les trois entrées de notification (RF-702, voir
 * doc/architecture/09-domaine-objectifs-notifications.md) : {@link DebitThresholdInput},
 * {@link BalanceFloorInput} et {@link ObjectifReachableInput}.
 *
 * <p>Une méthode par règle, volontairement : aucune entrée d'évaluation commune n'est produite.
 * C'est ici, et non plus dans les règles, que les modèles du budget sont traduits en records
 * minimaux. Depuis NOTIF-010, chaque méthode reçoit uniquement les fragments dont la règle a
 * besoin (import bancaire, solde de départ, objectifs, placements), lus par l'appelant via les
 * ports de lecture : la factory ne connaît plus {@code BudgetDataModel}. Les seuils sont fournis
 * par l'appelant (paramètres de notification), la factory ne dépend donc pas du package
 * {@code notification}.
 */
public final class NotificationInputFactory {

    private NotificationInputFactory() {
    }

    /**
     * @param bankImport import bancaire courant ({@code null} accepté : aucune transaction)
     * @param threshold seuil de débit configuré ({@code null} si non paramétré)
     */
    public static DebitThresholdInput debitThreshold(BankImportModel bankImport, BigDecimal threshold) {
        List<DebitThresholdInput.Transaction> transactions = new ArrayList<>();
        if (bankImport != null && bankImport.transactions() != null) {
            for (BankTransactionModel tx : bankImport.transactions()) {
                transactions.add(new DebitThresholdInput.Transaction(tx.id(), tx.date(), tx.label(), tx.amount()));
            }
        }
        return new DebitThresholdInput(threshold, transactions);
    }

    /**
     * @param bankImport     import bancaire courant ({@code null} accepté : aucune transaction)
     * @param openingBalance solde de départ des paramètres ({@code null} traité comme zéro)
     * @param floor          seuil plancher configuré ({@code null} si non paramétré)
     */
    public static BalanceFloorInput balanceFloor(BankImportModel bankImport, BigDecimal openingBalance,
            BigDecimal floor) {
        List<BalanceFloorInput.AccountTransactionAmount> imported = new ArrayList<>();
        List<BalanceFloorInput.PendingAmount> pending = new ArrayList<>();
        if (bankImport != null) {
            if (bankImport.transactions() != null) {
                for (BankTransactionModel tx : bankImport.transactions()) {
                    imported.add(new BalanceFloorInput.AccountTransactionAmount(tx.amount()));
                }
            }
            if (bankImport.pendingOperations() != null) {
                for (PendingOperationModel op : bankImport.pendingOperations()) {
                    pending.add(new BalanceFloorInput.PendingAmount(op.status(), op.amount()));
                }
            }
        }
        return new BalanceFloorInput(floor, openingBalance != null ? openingBalance : BigDecimal.ZERO,
                imported, pending);
    }

    /**
     * Variante CPT-20F (back/doc/architecture/35-backlog-comptes-courants-multiples.md, section 3.7) :
     * le solde de départ est déjà le cumul des comptes courants à la date du jour
     * ({@link AccountBalanceAggregator#consolidate}), qui intègre à son tour les transactions
     * qualifiantes de chaque compte (section 3.7 : base automatique ou manuelle + transactions du
     * compte jusqu'à la date retenue). Contrairement à {@link #balanceFloor(BankImportModel,
     * BigDecimal, BigDecimal)}, les transactions importées ne sont donc pas réinjectées ici (elles
     * le seraient en double) : seules les opérations en attente le sont, au même titre que l'autre
     * variante — {@link AccountBalanceAggregator} ne les connaît pas.
     *
     * @param bankImport        import bancaire courant, pour ses seules opérations en attente
     *         ({@code null} accepté : aucune opération en attente)
     * @param cumulativeBalance cumul des comptes courants à la date du jour (CPT-20D-1/CPT-20F)
     * @param floor             seuil plancher configuré ({@code null} si non paramétré)
     */
    public static BalanceFloorInput balanceFloorFromAccountsCumul(BankImportModel bankImport,
            BigDecimal cumulativeBalance, BigDecimal floor) {
        List<BalanceFloorInput.PendingAmount> pending = new ArrayList<>();
        if (bankImport != null && bankImport.pendingOperations() != null) {
            for (PendingOperationModel op : bankImport.pendingOperations()) {
                pending.add(new BalanceFloorInput.PendingAmount(op.status(), op.amount()));
            }
        }
        return new BalanceFloorInput(floor, cumulativeBalance != null ? cumulativeBalance : BigDecimal.ZERO,
                Collections.emptyList(), pending);
    }

    /**
     * @param objectifs  objectifs courants ({@code null} accepté : aucun objectif)
     * @param placements placements courants, pour leur solde ({@code null} accepté : aucun placement)
     */
    public static ObjectifReachableInput objectifReachable(List<ObjectifModel> objectifs,
            List<PlacementModel> placements) {
        List<ObjectifReachableInput.GoalCoverage> goals = new ArrayList<>();
        for (ObjectifModel objectif : objectifs != null ? objectifs : List.<ObjectifModel>of()) {
            List<ObjectifReachableInput.Allocation> allocations = new ArrayList<>();
            for (ObjectifAllocationModel allocation : objectif.getEffectiveAllocations()) {
                allocations.add(new ObjectifReachableInput.Allocation(
                        allocation.placementId(), allocation.getEffectiveAmount()));
            }
            goals.add(new ObjectifReachableInput.GoalCoverage(
                    objectif.id(), objectif.label(), objectif.getEffectiveTargetAmount(), allocations));
        }
        List<PlacementBalanceSnapshot> balances = new ArrayList<>();
        for (PlacementModel placement : placements != null ? placements : List.<PlacementModel>of()) {
            balances.add(new PlacementBalanceSnapshot(placement.id(), placement.balance()));
        }
        return new ObjectifReachableInput(goals, balances);
    }

    /**
     * @param charges     charges courantes ({@code null} accepté : aucune charge)
     * @param monthsAhead nombre de mois d'anticipation (défaut 1 si <= 0)
     */
    public static PeriodicExpenseDueInput periodicExpenseDue(List<ChargeModel> charges, int monthsAhead) {
        int currentMonth = LocalDate.now().getMonthValue();
        List<PeriodicExpenseDueInput.PeriodicExpenseLine> lines = new ArrayList<>();
        if (charges != null) {
            for (ChargeModel c : charges) {
                if (c.dueMonths() != null && !c.dueMonths().isEmpty()) {
                    lines.add(new PeriodicExpenseDueInput.PeriodicExpenseLine(
                            c.id(), c.label(), c.getAmountPerDueOccurrence(), c.dueMonths()));
                }
            }
        }
        return new PeriodicExpenseDueInput(lines, currentMonth, monthsAhead > 0 ? monthsAhead : 1);
    }
}
