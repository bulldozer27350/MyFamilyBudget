package com.moe.myfamilybudget.application.usecase.notifications;

import java.math.BigDecimal;

/**
 * Commande de mise à jour des paramètres de notification (R-87, SILO-318).
 *
 * <p>Transmise par le module {@code web} (aujourd'hui {@code NotificationsServiceImpl}) après
 * désérialisation du DTO HTTP.
 *
 * @param notificationEmailAddress adresse mail de destination des alertes par mail (DA-17) ;
 *                                 vide/absente désactive le canal mail
 */
public record NotificationParametersSaveCommand(
        Boolean debitThresholdEnabled,
        BigDecimal debitThresholdAmount,
        Boolean balanceFloorEnabled,
        BigDecimal balanceFloorAmount,
        Boolean objectifReachableEnabled,
        Boolean quietHoursEnabled,
        String quietHoursStart,
        String quietHoursEnd,
        Boolean periodicExpenseDueEnabled,
        Integer periodicExpenseDueMonthsAhead,
        String notificationEmailAddress) {

    public NotificationParametersSaveCommand(
            Boolean debitThresholdEnabled,
            BigDecimal debitThresholdAmount,
            Boolean balanceFloorEnabled,
            BigDecimal balanceFloorAmount,
            Boolean objectifReachableEnabled,
            Boolean quietHoursEnabled,
            String quietHoursStart,
            String quietHoursEnd,
            Boolean periodicExpenseDueEnabled,
            Integer periodicExpenseDueMonthsAhead) {
        this(debitThresholdEnabled, debitThresholdAmount, balanceFloorEnabled, balanceFloorAmount,
                objectifReachableEnabled, quietHoursEnabled, quietHoursStart, quietHoursEnd,
                periodicExpenseDueEnabled, periodicExpenseDueMonthsAhead, null);
    }

    public NotificationParametersSaveCommand(
            Boolean debitThresholdEnabled,
            BigDecimal debitThresholdAmount,
            Boolean balanceFloorEnabled,
            BigDecimal balanceFloorAmount,
            Boolean objectifReachableEnabled,
            Boolean quietHoursEnabled,
            String quietHoursStart,
            String quietHoursEnd) {
        this(debitThresholdEnabled, debitThresholdAmount, balanceFloorEnabled, balanceFloorAmount,
                objectifReachableEnabled, quietHoursEnabled, quietHoursStart, quietHoursEnd,
                false, 1, null);
    }
}
