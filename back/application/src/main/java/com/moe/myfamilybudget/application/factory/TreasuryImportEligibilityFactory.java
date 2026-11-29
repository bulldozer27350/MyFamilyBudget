package com.moe.myfamilybudget.application.factory;

import java.util.ArrayList;
import java.util.List;

import com.moe.myfamilybudget.domain.bankpointage.model.BankImportModel.PendingOperationModel;
import com.moe.myfamilybudget.domain.treasury.model.ChargeModel;

/**
 * PROV-17 (voir doc/architecture/29-backlog-import-previsions-operations-en-cours.md) : calcule,
 * pour un mois donne, les charges de Tresorerie eligibles a l'import dans les operations en cours
 * de Banque/Pointage.
 *
 * <p>Logique pure (aucune lecture de port, aucune ecriture) : l'appelant fournit les fragments deja
 * lus ({@code BudgetReader.getCharges()}, operations en cours existantes), a l'image de
 * {@link AnalyseInputFactory}/{@link PointageInputFactory} — cette composition croise des donnees de
 * deux silos (Tresorerie, Banque/Pointage) et vit donc exclusivement cote integrateur.
 *
 * <p>Pas encore cablee sur un port de lecture ni exposee en REST : PROV-18 (lecture) et PROV-19
 * (ecriture) s'appuieront sur {@link #eligibleChargesForImport}.
 *
 * <p>Ecart signale : ce calcul ne verifie pas la periode d'activite de la charge ({@code start}/
 * {@code end}), uniquement {@code certain}, {@code dueMonths} et l'absence de lien existant — le
 * backlog PROV-17 ne liste que ces trois criteres ; a confirmer si une charge inactive ce mois-la
 * (ex. {@code end} deja passe) doit aussi etre exclue.
 */
public final class TreasuryImportEligibilityFactory {

    private static final String TREASURY_IMPORT_ORIGIN = "treasury-import";

    private TreasuryImportEligibilityFactory() {
    }

    /**
     * @param monthISO           mois cible au format {@code YYYY-MM}
     * @param charges            charges de Tresorerie courantes ({@code null} accepte : aucune charge)
     * @param existingPendingOps operations en cours existantes, tous mois confondus ({@code null}
     *                            accepte : aucune operation)
     * @return les charges eligibles a l'import pour ce mois, dans l'ordre d'entree : {@code certain()
     *         == true}, {@code monthISO} present dans {@code dueMonths()}, et pas deja liees a une
     *         operation {@code origin = "treasury-import"} pour ce couple (charge, mois).
     */
    public static List<ChargeModel> eligibleChargesForImport(
            String monthISO,
            List<ChargeModel> charges,
            List<PendingOperationModel> existingPendingOps) {
        List<ChargeModel> eligible = new ArrayList<>();
        int month = parseMonth(monthISO);
        if (month < 1 || charges == null) {
            return eligible;
        }
        for (ChargeModel charge : charges) {
            if (charge == null || !charge.certain()) {
                continue;
            }
            if (charge.dueMonths() == null || !charge.dueMonths().contains(month)) {
                continue;
            }
            if (alreadyImportedForMonth(charge.id(), monthISO, existingPendingOps)) {
                continue;
            }
            eligible.add(charge);
        }
        return eligible;
    }

    private static boolean alreadyImportedForMonth(
            String chargeId, String monthISO, List<PendingOperationModel> existingPendingOps) {
        if (existingPendingOps == null) {
            return false;
        }
        for (PendingOperationModel op : existingPendingOps) {
            if (op == null || !TREASURY_IMPORT_ORIGIN.equals(op.origin())) {
                continue;
            }
            if (chargeId == null || !chargeId.equals(op.budgetLineId())) {
                continue;
            }
            String opDate = op.date();
            if (opDate != null && opDate.length() >= 7 && monthISO.equals(opDate.substring(0, 7))) {
                return true;
            }
        }
        return false;
    }

    private static int parseMonth(String monthISO) {
        if (monthISO == null || monthISO.length() < 7) {
            return -1;
        }
        try {
            return Integer.parseInt(monthISO.substring(5, 7));
        } catch (NumberFormatException e) {
            return -1;
        }
    }
}
