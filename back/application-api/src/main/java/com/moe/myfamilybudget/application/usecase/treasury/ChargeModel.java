package com.moe.myfamilybudget.application.usecase.treasury;

import java.math.BigDecimal;
import java.util.List;

/** Modèle applicatif d'une charge (R-82, mirroir de {@code domain.treasury.model.ChargeModel}). */
public record ChargeModel(
    String id,
    String label,
    BigDecimal monthly,
    String start,
    String end,
    BigDecimal growthRate,
    String categoryId,
    String notes,
    List<Integer> dueMonths,
    boolean certain
) {
    public ChargeModel(String id, String label, BigDecimal monthly, String start, String end,
                       BigDecimal growthRate, String categoryId, String notes) {
        this(id, label, monthly, start, end, growthRate, categoryId, notes, List.of(), false);
    }

    /** Rétro-compatible (ajout de {@code dueMonths} en PROV-01, sans {@code certain}). */
    public ChargeModel(String id, String label, BigDecimal monthly, String start, String end,
                       BigDecimal growthRate, String categoryId, String notes, List<Integer> dueMonths) {
        this(id, label, monthly, start, end, growthRate, categoryId, notes, dueMonths, false);
    }
}
