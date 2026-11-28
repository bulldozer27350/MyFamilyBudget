package com.moe.myfamilybudget.application.usecase.analysis;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Détail mensuel du suivi d'une ligne périodique (PROV-07, PROV-08).
 */
public record MonthlyProvisionStatusModel(
        String monthISO,
        boolean isDueMonth,
        boolean provisioned,
        BigDecimal provisionAmount,
        BigDecimal expenseAmount,
        BigDecimal cumulativeBalance
) {
    public MonthlyProvisionStatusModel {
        if (monthISO == null) monthISO = "";
        provisionAmount = provisionAmount != null ? provisionAmount.setScale(2, RoundingMode.HALF_UP) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        expenseAmount = expenseAmount != null ? expenseAmount.setScale(2, RoundingMode.HALF_UP) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        cumulativeBalance = cumulativeBalance != null ? cumulativeBalance.setScale(2, RoundingMode.HALF_UP) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    }
}
