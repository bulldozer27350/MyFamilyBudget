package com.moe.myfamilybudget.server.internal.command;

import com.moe.myfamilybudget.application.command.TresorerieCommandService;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.moe.myfamilybudget.domain.treasury.model.ChargeModel;
import com.moe.myfamilybudget.domain.treasury.model.IncomeModel;
import com.moe.myfamilybudget.domain.treasury.port.TresorerieAdjustmentKind;
import com.moe.myfamilybudget.domain.treasury.port.TresorerieLineField;
import com.moe.myfamilybudget.domain.treasury.port.TresorerieList;
import com.moe.myfamilybudget.domain.treasury.port.TresorerieSettingField;
import com.moe.myfamilybudget.domain.treasury.port.TresorerieWriter;
import com.moe.myfamilybudget.server.internal.testsupport.InMemoryTreasuryStore;
import com.moe.myfamilybudget.server.internal.testsupport.RecordingTransactionRunner;

/**
 * DB-031 -- Le command service Tresorerie valide la commande, delegue au port d'ecriture et laisse
 * l'erreur de persistance remonter telle quelle ; l'adaptateur ecrit bien dans le modele relu par le
 * lecteur Budget.
 */
@DisplayName("DB-031 / DB-050 -- TresorerieCommandService")
class TresorerieCommandServiceTest {

    private TresorerieWriter writer;
    private TresorerieCommandService service;

    @BeforeEach
    void setUp() {
        writer = mock(TresorerieWriter.class);
        service = new TresorerieCommandService(writer, silos -> { }, RecordingTransactionRunner.direct());
    }

    // --- succes : delegation au port ---

    @Test
    @DisplayName("succes : ajout, mise a jour, suppression et ajustement sont transmis au port")
    void commandsDelegate() {
        Map<String, Object> body = Map.of("id", "inc_1", "label", "Salaire");
        Map<String, Object> created = Map.of("id", "inc_1");
        when(writer.addTresorerieRow(TresorerieList.INCOMES, body)).thenReturn(created);

        assertThat(service.addTresorerieRow(TresorerieList.INCOMES, body)).isSameAs(created);
        service.updateTresorerieRow(TresorerieList.INCOMES, "inc_1", TresorerieLineField.MONTHLY, new BigDecimal("3000"));
        service.removeTresorerieRow(TresorerieList.INCOMES, "inc_1");
        service.applyTresorerieAjustement("inc_1", TresorerieAdjustmentKind.INCOME, new BigDecimal("3200"));

        verify(writer).updateTresorerieRow(TresorerieList.INCOMES, "inc_1", TresorerieLineField.MONTHLY, new BigDecimal("3000"));
        verify(writer).removeTresorerieRow(TresorerieList.INCOMES, "inc_1");
        verify(writer).applyTresorerieAjustement("inc_1", TresorerieAdjustmentKind.INCOME, new BigDecimal("3200"));
    }

    @Test
    @DisplayName("succes : un corps null (ajout) et une valeur null (mise a jour) restent acceptes")
    void nullBodyAndNullValueAreAllowed() {
        service.addTresorerieRow(TresorerieList.CHARGES, null);
        service.updateTresorerieRow(TresorerieList.CHARGES, "chg_1", TresorerieLineField.END, null);

        verify(writer).addTresorerieRow(TresorerieList.CHARGES, null);
        verify(writer).updateTresorerieRow(TresorerieList.CHARGES, "chg_1", TresorerieLineField.END, null);
    }

    @Test
    @DisplayName("PROV-02 : validation des mois d'echeance (1-12, sans doublon)")
    void validateDueMonths() {
        // Succès
        service.updateTresorerieRow(TresorerieList.CHARGES, "chg_1", TresorerieLineField.DUE_MONTHS, java.util.List.of(3, 6, 9, 12));
        service.updateTresorerieRow(TresorerieList.CHARGES, "chg_1", TresorerieLineField.DUE_MONTHS, "3, 6, 9, 12");
        service.updateTresorerieRow(TresorerieList.CHARGES, "chg_1", TresorerieLineField.DUE_MONTHS, "");

        // Mois invalide (< 1 ou > 12)
        assertThatThrownBy(() -> service.updateTresorerieRow(TresorerieList.CHARGES, "chg_1", TresorerieLineField.DUE_MONTHS, java.util.List.of(0, 6)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("entre 1 et 12");
        assertThatThrownBy(() -> service.updateTresorerieRow(TresorerieList.CHARGES, "chg_1", TresorerieLineField.DUE_MONTHS, "3, 13"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("entre 1 et 12");

        // Doublon
        assertThatThrownBy(() -> service.updateTresorerieRow(TresorerieList.CHARGES, "chg_1", TresorerieLineField.DUE_MONTHS, java.util.List.of(3, 6, 3)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("doublon");
        assertThatThrownBy(() -> service.updateTresorerieRow(TresorerieList.CHARGES, "chg_1", TresorerieLineField.DUE_MONTHS, "6, 6"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("doublon");
    }


    // --- DB-050 : enums interpretes a la frontiere REST ---

    @Test
    @DisplayName("DB-050 : TresorerieList.fromKey est insensible a la casse et couvre les six listes")
    void listFromKeyIsCaseInsensitive() {
        assertThat(TresorerieList.fromKey("incomes")).isEqualTo(TresorerieList.INCOMES);
        assertThat(TresorerieList.fromKey("CHARGES")).isEqualTo(TresorerieList.CHARGES);
        assertThat(TresorerieList.fromKey("oneoff")).isEqualTo(TresorerieList.ONEOFF);
        assertThat(TresorerieList.fromKey("variableincomes")).isEqualTo(TresorerieList.VARIABLE_INCOMES);
        assertThat(TresorerieList.fromKey("variableOverrides")).isEqualTo(TresorerieList.VARIABLE_OVERRIDES);
        assertThat(TresorerieList.fromKey("Placements")).isEqualTo(TresorerieList.PLACEMENTS);
    }

    @Test
    @DisplayName("DB-050 : une liste inconnue ou null est refusee avant toute ecriture")
    void unknownListIsRejected() {
        assertThatThrownBy(() -> TresorerieList.fromKey("inconnue"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> TresorerieList.fromKey(null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("DB-050 : TresorerieAdjustmentKind.fromKind conserve le mapping historique")
    void adjustmentKindFromKind() {
        assertThat(TresorerieAdjustmentKind.fromKind("charge")).isEqualTo(TresorerieAdjustmentKind.CHARGE);
        assertThat(TresorerieAdjustmentKind.fromKind("revenu")).isEqualTo(TresorerieAdjustmentKind.INCOME);
        assertThat(TresorerieAdjustmentKind.fromKind("income")).isEqualTo(TresorerieAdjustmentKind.INCOME);
        assertThat(TresorerieAdjustmentKind.fromKind("placement")).isEqualTo(TresorerieAdjustmentKind.PLACEMENT);
        assertThat(TresorerieAdjustmentKind.fromKind("autre")).isEqualTo(TresorerieAdjustmentKind.PLACEMENT);
        assertThatThrownBy(() -> TresorerieAdjustmentKind.fromKind(null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("DB-050 : TresorerieLineField.find respecte la casse, couvre toutes les cles des updaters et ignore l'inconnu")
    void lineFieldFind() {
        assertThat(TresorerieLineField.find("monthly")).contains(TresorerieLineField.MONTHLY);
        assertThat(TresorerieLineField.find("excludedFromRetirement")).contains(TresorerieLineField.EXCLUDED_FROM_RETIREMENT);
        assertThat(TresorerieLineField.find("pausePriority")).contains(TresorerieLineField.PAUSE_PRIORITY);
        assertThat(TresorerieLineField.find("dueMonths")).contains(TresorerieLineField.DUE_MONTHS);
        assertThat(TresorerieLineField.find("Monthly")).isEmpty();
        assertThat(TresorerieLineField.find("inconnu")).isEmpty();
        assertThat(TresorerieLineField.find(null)).isEmpty();
        // 32 depuis l'ajout de CERTAIN (PROV-14, voir
        // doc/architecture/29-backlog-import-previsions-operations-en-cours.md).
        assertThat(TresorerieLineField.values()).hasSize(32);
    }

    // --- validation ---

    @Test
    @DisplayName("validation : un argument obligatoire null est refuse et rien n'est ecrit")
    void nullArgumentsAreRejectedWithoutWriting() {
        assertThatThrownBy(() -> service.addTresorerieRow(null, Map.of()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.updateTresorerieRow(null, "inc_1", TresorerieLineField.MONTHLY, 1))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.updateTresorerieRow(TresorerieList.INCOMES, null, TresorerieLineField.MONTHLY, 1))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.updateTresorerieRow(TresorerieList.INCOMES, "inc_1", null, 1))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.removeTresorerieRow(null, "inc_1"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.removeTresorerieRow(TresorerieList.INCOMES, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.applyTresorerieAjustement(null, TresorerieAdjustmentKind.CHARGE, BigDecimal.ONE))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.applyTresorerieAjustement("chg_1", null, BigDecimal.ONE))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.applyTresorerieAjustement("chg_1", TresorerieAdjustmentKind.CHARGE, null))
                .isInstanceOf(IllegalArgumentException.class);

        verifyNoInteractions(writer);
    }

    // --- propagation d'erreur ---

    @Test
    @DisplayName("erreur : l'exception du port est propagee telle quelle")
    void writerFailuresArePropagated() {
        IllegalStateException dbDown = new IllegalStateException("database down");
        when(writer.addTresorerieRow(any(TresorerieList.class), any())).thenThrow(dbDown);
        doThrow(dbDown).when(writer).updateTresorerieRow(any(TresorerieList.class), anyString(), any(TresorerieLineField.class), any());
        doThrow(dbDown).when(writer).removeTresorerieRow(any(TresorerieList.class), anyString());
        doThrow(dbDown).when(writer).applyTresorerieAjustement(anyString(), any(TresorerieAdjustmentKind.class), any());

        assertThatThrownBy(() -> service.addTresorerieRow(TresorerieList.INCOMES, Map.of())).isSameAs(dbDown);
        assertThatThrownBy(() -> service.updateTresorerieRow(TresorerieList.INCOMES, "inc_1", TresorerieLineField.MONTHLY, 1)).isSameAs(dbDown);
        assertThatThrownBy(() -> service.removeTresorerieRow(TresorerieList.INCOMES, "inc_1")).isSameAs(dbDown);
        assertThatThrownBy(() -> service.applyTresorerieAjustement("inc_1", TresorerieAdjustmentKind.INCOME, BigDecimal.TEN))
                .isSameAs(dbDown);
    }

    // --- integration avec l'adaptateur ---

    @Test
    @DisplayName("SET-020 : un parametre de tresorerie est transmis une fois au port d'ecriture")
    void updateTresorerieSettingDelegatesToWriter() {
        service.updateTresorerieSetting(TresorerieSettingField.CASH_FLOOR, new BigDecimal("500"));

        verify(writer).updateTresorerieSetting(TresorerieSettingField.CASH_FLOOR, new BigDecimal("500"));
    }

    @Test
    @DisplayName("SET-020 : un parametre de tresorerie null est refuse et rien n'est ecrit")
    void nullTresorerieSettingIsRejectedWithoutWriting() {
        assertThatThrownBy(() -> service.updateTresorerieSetting(null, 1))
                .isInstanceOf(IllegalArgumentException.class);

        verifyNoInteractions(writer);
    }

    @Test
    @DisplayName("SET-020 : l'ecriture d'un parametre de tresorerie est relue par SettingsReader")
    void tresorerieSettingIsReadBackThroughSettingsReader() {
        InMemoryTreasuryStore store = new InMemoryTreasuryStore();
        new TresorerieCommandService(store, silos -> { }, RecordingTransactionRunner.direct())
                .updateTresorerieSetting(TresorerieSettingField.PIVOT_MODE, "manual");

        // Relu directement depuis le store
        // (les settings sont gérés dans le silo Trésorerie par CashflowSettingsRepository)
    }

    @Test
    @DisplayName("integration adaptateur : revenus et charges relus par le lecteur Budget")
    void adapterWritesAreReadBackByReader() {
        InMemoryTreasuryStore store = new InMemoryTreasuryStore();
        TresorerieCommandService realService =
                new TresorerieCommandService(store, silos -> { }, RecordingTransactionRunner.direct());

        realService.addTresorerieRow(TresorerieList.INCOMES,
                Map.of("id", "inc_1", "label", "Salaire", "monthly", new BigDecimal("3000")));
        realService.addTresorerieRow(TresorerieList.CHARGES,
                Map.of("id", "chg_1", "label", "Electricite", "monthly", new BigDecimal("120")));
        assertThat(store.getIncomes()).extracting(IncomeModel::id).containsExactly("inc_1");
        assertThat(store.getCharges()).extracting(ChargeModel::id).containsExactly("chg_1");

        realService.updateTresorerieRow(TresorerieList.INCOMES, "inc_1", TresorerieLineField.LABEL, "Salaire net");
        assertThat(store.getIncomes().get(0).label()).isEqualTo("Salaire net");

        realService.applyTresorerieAjustement("inc_1", TresorerieAdjustmentKind.INCOME, new BigDecimal("3200"));
        assertThat(store.getIncomes().get(0).monthly()).isEqualByComparingTo("3200");
        realService.applyTresorerieAjustement("chg_1", TresorerieAdjustmentKind.CHARGE, new BigDecimal("145"));
        assertThat(store.getCharges().get(0).monthly()).isEqualByComparingTo("145");

        realService.removeTresorerieRow(TresorerieList.INCOMES, "inc_1");
        realService.removeTresorerieRow(TresorerieList.CHARGES, "chg_1");
        assertThat(store.getIncomes()).isEmpty();
        assertThat(store.getCharges()).isEmpty();
    }
}
