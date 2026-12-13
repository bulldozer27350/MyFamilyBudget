package com.moe.myfamilybudget.application.factory;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.moe.myfamilybudget.domain.bankpointage.model.BankImportModel.PendingOperationModel;
import com.moe.myfamilybudget.domain.treasury.model.ChargeModel;

/**
 * PROV-17 (voir doc/architecture/29-backlog-import-previsions-operations-en-cours.md) :
 * {@link TreasuryImportEligibilityFactory} est une composition pure, testee independamment de tout
 * port de lecture ou de tout endpoint REST.
 */
class TreasuryImportEligibilityFactoryTest {

    private static ChargeModel charge(String id, boolean certain, List<Integer> dueMonths) {
        return new ChargeModel(id, "Charge " + id, BigDecimal.TEN, null, null, null, "cat_1", "", dueMonths, certain);
    }

    private static PendingOperationModel pendingOp(String budgetLineId, String date, String origin) {
        return new PendingOperationModel(
                "op_" + budgetLineId + "_" + date, date, date, "prelevement", "", "Operation importee",
                BigDecimal.TEN.negate(), "cat_1", "pending", null, null, "", Collections.emptyList(),
                budgetLineId, origin);
    }

    @Test
    void returnsChargeWhenCertainAndMonthIsDueAndNotYetImported() {
        List<ChargeModel> charges = List.of(charge("chg_1", true, List.of(9, 10, 11, 12)));

        List<ChargeModel> eligible = TreasuryImportEligibilityFactory.eligibleChargesForImport(
                "2026-09", charges, List.of());

        assertThat(eligible).extracting(ChargeModel::id).containsExactly("chg_1");
    }

    @Test
    void excludesChargeNotMarkedCertain() {
        List<ChargeModel> charges = List.of(charge("chg_1", false, List.of(9)));

        List<ChargeModel> eligible = TreasuryImportEligibilityFactory.eligibleChargesForImport(
                "2026-09", charges, List.of());

        assertThat(eligible).isEmpty();
    }

    @Test
    void returnsChargeWhenCertainAndDueMonthsIsNull() {
        // Convention partagee avec l'IHM (ChargesPanel) : dueMonths null/vide = due chaque mois
        // (ex. mensualite de pret ajoutee depuis la fiche du pret, sans mois d'echeance restreints).
        List<ChargeModel> charges = List.of(charge("chg_1", true, null));

        List<ChargeModel> eligible = TreasuryImportEligibilityFactory.eligibleChargesForImport(
                "2026-09", charges, List.of());

        assertThat(eligible).extracting(ChargeModel::id).containsExactly("chg_1");
    }

    @Test
    void returnsChargeWhenCertainAndDueMonthsIsEmpty() {
        List<ChargeModel> charges = List.of(charge("chg_1", true, List.of()));

        List<ChargeModel> eligible = TreasuryImportEligibilityFactory.eligibleChargesForImport(
                "2026-09", charges, List.of());

        assertThat(eligible).extracting(ChargeModel::id).containsExactly("chg_1");
    }

    @Test
    void excludesChargeWhenMonthIsNotADueMonth() {
        List<ChargeModel> charges = List.of(charge("chg_1", true, List.of(1, 2, 3)));

        List<ChargeModel> eligible = TreasuryImportEligibilityFactory.eligibleChargesForImport(
                "2026-09", charges, List.of());

        assertThat(eligible).isEmpty();
    }

    @Test
    void excludesChargeAlreadyImportedForThisMonth() {
        List<ChargeModel> charges = List.of(charge("chg_1", true, List.of(9)));
        List<PendingOperationModel> existing = List.of(
                pendingOp("chg_1", "2026-09-01", "treasury-import"));

        List<ChargeModel> eligible = TreasuryImportEligibilityFactory.eligibleChargesForImport(
                "2026-09", charges, existing);

        assertThat(eligible).isEmpty();
    }

    @Test
    void keepsChargeImportedForADifferentMonth() {
        List<ChargeModel> charges = List.of(charge("chg_1", true, List.of(9, 12)));
        List<PendingOperationModel> existing = List.of(
                pendingOp("chg_1", "2026-12-01", "treasury-import"));

        List<ChargeModel> eligible = TreasuryImportEligibilityFactory.eligibleChargesForImport(
                "2026-09", charges, existing);

        assertThat(eligible).extracting(ChargeModel::id).containsExactly("chg_1");
    }

    @Test
    void keepsChargeWhenExistingOperationOnSameMonthIsManualNotTreasuryImport() {
        List<ChargeModel> charges = List.of(charge("chg_1", true, List.of(9)));
        List<PendingOperationModel> existing = List.of(
                pendingOp("chg_1", "2026-09-01", "manual"));

        List<ChargeModel> eligible = TreasuryImportEligibilityFactory.eligibleChargesForImport(
                "2026-09", charges, existing);

        assertThat(eligible).extracting(ChargeModel::id).containsExactly("chg_1");
    }

    @Test
    void returnsEmptyListWhenMonthISOIsNullOrInvalid() {
        List<ChargeModel> charges = List.of(charge("chg_1", true, List.of(9)));

        assertThat(TreasuryImportEligibilityFactory.eligibleChargesForImport(null, charges, List.of())).isEmpty();
        assertThat(TreasuryImportEligibilityFactory.eligibleChargesForImport("2026", charges, List.of())).isEmpty();
    }

    @Test
    void returnsEmptyListWhenNoChargesProvided() {
        assertThat(TreasuryImportEligibilityFactory.eligibleChargesForImport("2026-09", null, List.of())).isEmpty();
        assertThat(TreasuryImportEligibilityFactory.eligibleChargesForImport("2026-09", List.of(), null)).isEmpty();
    }

    @Test
    void resolveImportDateUsesFirstDayOfTargetMonthWhenNotTheCurrentMonth() {
        String date = TreasuryImportEligibilityFactory.resolveImportDate("2026-05", LocalDate.of(2026, 9, 15));

        assertThat(date).isEqualTo("2026-05-01");
    }

    @Test
    void resolveImportDateUsesTodayWhenTargetMonthIsTheCurrentMonth() {
        String date = TreasuryImportEligibilityFactory.resolveImportDate("2026-09", LocalDate.of(2026, 9, 15));

        assertThat(date).isEqualTo("2026-09-15");
    }

    // ------------------------------------------------------------------
    // PROV-20 : isSourceChargeModified / isSourceChargeDeleted
    // ------------------------------------------------------------------

    @Test
    void sourceChargeIndicatorsAreFalseWhenChargeStillMatchesTheImportedOperation() {
        ChargeModel charge = charge("chg_1", true, List.of(9));
        PendingOperationModel op = new PendingOperationModel(
                "op_1", "2026-09-01", "2026-09-01", "prelevement", "", "Charge 1",
                charge.getAmountPerDueOccurrence().negate(), "cat_1", "pending", null, null, "",
                Collections.emptyList(), "chg_1", "treasury-import");

        assertThat(TreasuryImportEligibilityFactory.isSourceChargeModified(op, List.of(charge))).isFalse();
        assertThat(TreasuryImportEligibilityFactory.isSourceChargeDeleted(op, List.of(charge))).isFalse();
    }

    @Test
    void sourceChargeIsModifiedWhenAmountDiffersFromTheImportedOperation() {
        ChargeModel charge = new ChargeModel(
                "chg_1", "Charge 1", new BigDecimal("1500"), null, null, null, "cat_1", "", List.of(9), true);
        PendingOperationModel op = pendingOp("chg_1", "2026-09-01", "treasury-import");

        assertThat(TreasuryImportEligibilityFactory.isSourceChargeModified(op, List.of(charge))).isTrue();
        assertThat(TreasuryImportEligibilityFactory.isSourceChargeDeleted(op, List.of(charge))).isFalse();
    }

    @Test
    void sourceChargeIsModifiedWhenCategoryDiffersFromTheImportedOperation() {
        ChargeModel charge = charge("chg_1", true, List.of(9));
        PendingOperationModel op = new PendingOperationModel(
                "op_1", "2026-09-01", "2026-09-01", "prelevement", "", "Charge 1",
                charge.getAmountPerDueOccurrence().negate(), "cat_autre", "pending", null, null, "",
                Collections.emptyList(), "chg_1", "treasury-import");

        assertThat(TreasuryImportEligibilityFactory.isSourceChargeModified(op, List.of(charge))).isTrue();
    }

    @Test
    void sourceChargeIsDeletedWhenNoChargeMatchesTheBudgetLineIdAnymore() {
        PendingOperationModel op = pendingOp("chg_disparue", "2026-09-01", "treasury-import");

        assertThat(TreasuryImportEligibilityFactory.isSourceChargeDeleted(op, List.of())).isTrue();
        assertThat(TreasuryImportEligibilityFactory.isSourceChargeModified(op, List.of())).isFalse();
    }

    @Test
    void sourceChargeIndicatorsAreFalseForOperationsNotOriginatingFromATreasuryImport() {
        ChargeModel charge = new ChargeModel(
                "chg_1", "Charge 1", new BigDecimal("1500"), null, null, null, "cat_autre", "", List.of(9), true);
        PendingOperationModel manualOp = pendingOp("chg_1", "2026-09-01", "manual");

        assertThat(TreasuryImportEligibilityFactory.isSourceChargeModified(manualOp, List.of(charge))).isFalse();
        assertThat(TreasuryImportEligibilityFactory.isSourceChargeDeleted(manualOp, List.of(charge))).isFalse();
    }

    @Test
    void sourceChargeIndicatorsAreFalseWhenOperationOrChargesAreNull() {
        assertThat(TreasuryImportEligibilityFactory.isSourceChargeModified(null, List.of())).isFalse();
        assertThat(TreasuryImportEligibilityFactory.isSourceChargeDeleted(null, List.of())).isFalse();

        PendingOperationModel op = pendingOp("chg_1", "2026-09-01", "treasury-import");
        assertThat(TreasuryImportEligibilityFactory.isSourceChargeModified(op, null)).isFalse();
        assertThat(TreasuryImportEligibilityFactory.isSourceChargeDeleted(op, null)).isTrue();
    }
}
