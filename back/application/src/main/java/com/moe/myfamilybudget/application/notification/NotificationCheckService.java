package com.moe.myfamilybudget.application.notification;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.moe.myfamilybudget.application.factory.AccountBalanceAggregator;
import com.moe.myfamilybudget.application.factory.NotificationInputFactory;
import com.moe.myfamilybudget.domain.bankpointage.model.Account;
import com.moe.myfamilybudget.domain.bankpointage.model.BankImportModel;
import com.moe.myfamilybudget.domain.bankpointage.port.AccountStore;
import com.moe.myfamilybudget.domain.bankpointage.port.BankReader;
import com.moe.myfamilybudget.domain.goals.port.GoalReader;
import com.moe.myfamilybudget.domain.notifications.calculation.BalanceFloorInput;
import com.moe.myfamilybudget.domain.notifications.calculation.NotificationDispatchService;
import com.moe.myfamilybudget.domain.notifications.calculation.NotificationDispatchService.RuleInputs;
import com.moe.myfamilybudget.domain.treasury.model.TresorerieSettingsModel;
import com.moe.myfamilybudget.domain.treasury.port.BudgetReader;
import com.moe.myfamilybudget.domain.treasury.port.TresorerieSettingsReader;
import com.moe.myfamilybudget.domain.wealth.port.PatrimoineReader;

/**
 * Contrôle des notifications, côté application (SILO-180) : assemble l'entrée de chaque règle à partir des
 * fragments lus via les ports de lecture des autres silos ({@link BankReader}, {@link TresorerieSettingsReader},
 * {@link GoalReader}, {@link PatrimoineReader}, {@link AccountStore}) et de {@link NotificationInputFactory},
 * puis délègue le contrôle au silo Notifications ({@link NotificationDispatchService}). Le silo ne connaît
 * ainsi aucun autre silo (D1).
 *
 * <p>Depuis NOTIF-010, les lectures ne sont effectuées que pour les règles actives : chaque entrée est une
 * fonction des paramètres de notification, appelée par le silo uniquement si la règle est active.
 *
 * <p>CPT-20F (back/doc/architecture/35-backlog-comptes-courants-multiples.md, section 3.7) : le solde
 * utilisé par l'alerte de solde plancher part désormais du cumul des comptes courants
 * ({@link AccountBalanceAggregator}), à la place du seul solde de départ global de Trésorerie, avec le
 * même repli (aucun compte, ou aucun compte réglé alors que les réglages globaux le sont) que
 * CPT-20D-2/CPT-20D-3.
 */
@Service
public class NotificationCheckService {

    private final NotificationDispatchService dispatchService;
    private final BankReader bankReader;
    private final TresorerieSettingsReader tresorerieSettingsReader;
    private final GoalReader goalReader;
    private final PatrimoineReader patrimoineReader;
    private final BudgetReader budgetReader;
    private final AccountStore accountStore;

    public NotificationCheckService(NotificationDispatchService dispatchService, BankReader bankReader,
            TresorerieSettingsReader tresorerieSettingsReader, GoalReader goalReader,
            PatrimoineReader patrimoineReader) {
        this(dispatchService, bankReader, tresorerieSettingsReader, goalReader, patrimoineReader,
                (BudgetReader) null, (AccountStore) null);
    }

    public NotificationCheckService(NotificationDispatchService dispatchService, BankReader bankReader,
            TresorerieSettingsReader tresorerieSettingsReader, GoalReader goalReader,
            PatrimoineReader patrimoineReader, BudgetReader budgetReader, AccountStore accountStore) {
        this.dispatchService = dispatchService;
        this.bankReader = bankReader;
        this.tresorerieSettingsReader = tresorerieSettingsReader;
        this.goalReader = goalReader;
        this.patrimoineReader = patrimoineReader;
        this.budgetReader = budgetReader;
        this.accountStore = accountStore;
    }

    @Autowired
    public NotificationCheckService(NotificationDispatchService dispatchService, BankReader bankReader,
            TresorerieSettingsReader tresorerieSettingsReader, GoalReader goalReader,
            PatrimoineReader patrimoineReader, Optional<BudgetReader> budgetReader,
            Optional<AccountStore> accountStore) {
        this(dispatchService, bankReader, tresorerieSettingsReader, goalReader, patrimoineReader,
                budgetReader != null ? budgetReader.orElse(null) : null,
                accountStore != null ? accountStore.orElse(null) : null);
    }

    /** Contrôle déclenché après une mutation du budget. Retourne le nombre d'alertes envoyées. */
    public int runAutomaticCheck() {
        return dispatchService.runAutomaticCheck(ruleInputs());
    }

    /** Contrôle manuel (bouton « Vérifier »). Retourne le nombre d'alertes envoyées. */
    public int runManualCheck() {
        return dispatchService.runManualCheck(ruleInputs());
    }

    private RuleInputs ruleInputs() {
        return new RuleInputs(
                settings -> NotificationInputFactory.debitThreshold(
                        bankReader.getBankImport(), settings.debitThresholdAmount()),
                settings -> balanceFloorInput(settings.balanceFloorAmount()),
                settings -> NotificationInputFactory.objectifReachable(
                        goalReader.getGoals(), patrimoineReader.getPlacements()),
                settings -> NotificationInputFactory.periodicExpenseDue(
                        budgetReader != null ? budgetReader.getCharges() : Collections.emptyList(),
                        settings.periodicExpenseDueMonthsAhead() != null ? settings.periodicExpenseDueMonthsAhead() : 1));
    }

    /**
     * Entrée de l'alerte de solde plancher (CPT-20F) : cumul des comptes courants (section 3.7) quand
     * il est disponible, sinon repli sur l'ancien solde de départ global de Trésorerie — même
     * condition de repli que {@link AccountBalanceAggregator#consolidate} (aucun compte, ou aucun
     * compte réglé alors que les réglages globaux le sont).
     */
    private BalanceFloorInput balanceFloorInput(BigDecimal floor) {
        BankImportModel bankImport = bankReader.getBankImport();
        Optional<AccountBalanceAggregator.CumulativeBalance> accountsBalance = accountsCumulativeBalance(bankImport);
        if (accountsBalance.isPresent()) {
            return NotificationInputFactory.balanceFloorFromAccountsCumul(
                    bankImport, accountsBalance.get().balance(), floor);
        }
        return NotificationInputFactory.balanceFloor(bankImport, openingBalance(), floor);
    }

    private Optional<AccountBalanceAggregator.CumulativeBalance> accountsCumulativeBalance(
            BankImportModel bankImport) {
        if (accountStore == null) {
            return Optional.empty();
        }
        List<Account> accounts = accountStore.findAll();
        TresorerieSettingsModel treasurySettings = tresorerieSettingsReader.getTresorerieSettings();
        return AccountBalanceAggregator.consolidate(accounts, bankImport,
                bankReader::findTransactionsByAccount, treasurySettings, LocalDate.now().toString());
    }

    /** Solde de départ des paramètres budgétaires ({@code null} traité comme zéro par la factory). */
    private BigDecimal openingBalance() {
        TresorerieSettingsModel treasurySettings = tresorerieSettingsReader.getTresorerieSettings();
        return treasurySettings != null ? treasurySettings.getEffectiveStartBalance() : null;
    }
}
