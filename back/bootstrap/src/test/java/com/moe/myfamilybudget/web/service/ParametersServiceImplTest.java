package com.moe.myfamilybudget.web.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import com.moe.myfamilybudget.application.settings.ObjectifsSettingsService;
import com.moe.myfamilybudget.application.mapper.SettingsMapper;
import com.moe.myfamilybudget.application.command.PatrimoineCommandService;
import com.moe.myfamilybudget.application.command.RetirementCommandService;
import com.moe.myfamilybudget.application.command.TresorerieCommandService;
import com.moe.myfamilybudget.application.command.SettingsCommandRouter;
import com.moe.myfamilybudget.application.command.SimulationSettingsCommandService;
import com.moe.myfamilybudget.application.command.EconomicAssumptionsCommandService;
import com.moe.myfamilybudget.application.command.TaxCommandService;
import com.moe.myfamilybudget.config.SiloMutationLockRegistry;
import com.moe.myfamilybudget.domain.treasury.core.persistence.JpaTreasuryStore;
import com.moe.myfamilybudget.domain.wealth.core.persistence.JpaWealthStore;
import com.moe.myfamilybudget.domain.wealth.core.persistence.WealthCategoryEntity;
import com.moe.myfamilybudget.domain.wealth.core.persistence.WealthCategoryRepository;
import com.moe.myfamilybudget.domain.wealth.core.persistence.WealthPlacementRepository;
import com.moe.myfamilybudget.domain.wealth.core.persistence.WealthRealEstateRepository;
import com.moe.myfamilybudget.server.internal.testsupport.InMemoryBankStore;
import com.moe.myfamilybudget.server.internal.testsupport.InMemoryTaxStore;
import com.moe.myfamilybudget.server.internal.testsupport.InMemoryRetirementStore;
import com.moe.myfamilybudget.server.internal.testsupport.InMemoryTreasuryStore;
import com.moe.myfamilybudget.server.internal.adapter.PatrimoinePersistenceAdapter;
import com.moe.myfamilybudget.server.internal.testsupport.CacheBackedAppSettings;
import com.moe.myfamilybudget.server.internal.testsupport.InMemoryObjectifsSettingsStore;
import com.moe.myfamilybudget.server.internal.testsupport.RecordingTransactionRunner;

class ParametersServiceImplTest {

    private final InMemoryBankStore bankStore = new InMemoryBankStore();

    private ParametersServiceImpl service;
    private SettingsMapper mapper;

    @BeforeEach
    void setUp() {
        mapper = new SettingsMapper();
        ObjectifsSettingsService objectifsSettingsService =
                new ObjectifsSettingsService(new InMemoryObjectifsSettingsStore());
        CacheBackedAppSettings appSettings = new CacheBackedAppSettings();
        // SET-020 : taxStore est partagé entre la lecture (taxSettingsReader) et le routeur d'écriture
        // ci-dessous, pour que childExitAge (silo Fiscalite) soit relu depuis la même instance que celle
        // où il a été écrit, au lieu du silo déconnecté créé par défaut dans SettingsCommandRouterTestFactory.
        InMemoryTaxStore taxStore = new InMemoryTaxStore();
        // R-40 : meme principe pour retireAge (silo Retraite), partage entre la lecture (retirementSettingsReader)
        // et le routeur d'ecriture ci-dessous, au lieu du silo deconnecte cree par defaut dans
        // SettingsCommandRouterTestFactory.
        InMemoryRetirementStore retirementStore = new InMemoryRetirementStore();
        // R-21 : meme principe pour tresorerieSettingsReader, plus lu depuis settingsAdapter (SILO-220 B2) mais
        // depuis le silo reel.
        InMemoryTreasuryStore treasuryStore = new InMemoryTreasuryStore();
        // R-30 : Patrimoine ne passe plus par PersistenceManager/PatrimoinePersistenceAdapter(manager) mais
        // par le silo (JpaWealthStore), route par PatrimoinePersistenceAdapter(JpaWealthStore, JpaTreasuryStore).
        // Categories d'actifs reellement tenues en memoire (le test exerce un cycle add/update/remove/lecture) ;
        // placements/immobilier/virements ne sont pas exerces ici, de simples mocks suffisent.
        List<WealthCategoryEntity> categoryStore = new ArrayList<>();
        WealthCategoryRepository categoryRepository = mock(WealthCategoryRepository.class);
        // JpaWealthStore lit/ecrit desormais via les methodes scopees au Workspace (DATA-003) ; les stubs
        // doivent cibler findAllByWorkspaceIdOrderByPositionAsc(UUID)/deleteAllByWorkspaceId(UUID) et non les
        // anciennes methodes non scopees findAllByOrderByPositionAsc()/deleteAll(), jamais appelees en pratique.
        when(categoryRepository.findAllByWorkspaceIdOrderByPositionAsc(org.mockito.ArgumentMatchers.any()))
                .thenAnswer(inv -> new ArrayList<>(categoryStore));
        when(categoryRepository.saveAll(org.mockito.ArgumentMatchers.<Iterable<WealthCategoryEntity>>any()))
                .thenAnswer(inv -> {
                    Iterable<WealthCategoryEntity> toSave = inv.getArgument(0);
                    List<WealthCategoryEntity> saved = new ArrayList<>();
                    toSave.forEach(e -> {
                        categoryStore.add(e);
                        saved.add(e);
                    });
                    return saved;
                });
        org.mockito.Mockito.doAnswer(inv -> {
            categoryStore.clear();
            return null;
        }).when(categoryRepository).deleteAllByWorkspaceId(org.mockito.ArgumentMatchers.any());
        JpaWealthStore wealthStore = new JpaWealthStore(
                mock(WealthPlacementRepository.class),
                mock(WealthRealEstateRepository.class),
                categoryRepository,
                mock(ApplicationEventPublisher.class));
        PatrimoinePersistenceAdapter patrimoine =
                new PatrimoinePersistenceAdapter(wealthStore, mock(JpaTreasuryStore.class));
        // R-61-15 : SettingsCommandRouterTestFactory.of(PersistenceManager, ...) depend du hub (retrait prevu
        // par R-61-21) ; le routeur est construit ici directement, mêmes instances partagées que l'overload à
        // quatre arguments de la factory (taxStore/retirementStore, pour childExitAge/retireAge, et appSettings,
        // pour simulateUntilAge/inflationRate, relus depuis les mêmes instances qu'en écriture) ; le silo
        // Trésorerie du routeur reste un InMemoryTreasuryStore déconnecté, comme avant ce patch (la factory
        // n'acceptait pas de treasuryStore partagé dans cet overload).
        SettingsCommandRouter settingsCommandRouter = new SettingsCommandRouter(
                objectifsSettingsService,
                new TaxCommandService(taxStore, silos -> { }, RecordingTransactionRunner.direct()),
                new RetirementCommandService(retirementStore, silos -> { }, RecordingTransactionRunner.direct()),
                new TresorerieCommandService(new InMemoryTreasuryStore(), silos -> { }, RecordingTransactionRunner.direct()),
                new SimulationSettingsCommandService(appSettings, silos -> { }, RecordingTransactionRunner.direct()),
                new EconomicAssumptionsCommandService(appSettings, silos -> { }, RecordingTransactionRunner.direct()));
        service = new ParametersServiceImpl(
                // R-40 : retireAge (silo Retraite) n'est plus lu depuis settingsAdapter (cache/blob settings
                // historique) mais depuis le silo reel, ici retirementStore (meme instance qu'en ecriture,
                // voir le commentaire plus haut).
                retirementStore,
                taxStore,
                treasuryStore,
                appSettings,
                appSettings,
                patrimoine,
                bankStore,
                retirementStore,
                mapper,
                objectifsSettingsService,
                new PatrimoineCommandService(patrimoine,
                        new SiloMutationLockRegistry(),
                        RecordingTransactionRunner.direct()),
                new SiloMutationLockRegistry(),
                settingsCommandRouter,
                RecordingTransactionRunner.direct());
    }

    @Test
    @DisplayName("getSettings() doit retourner 200 OK avec les données de paramètres et années calculées")
    void testGetSettings() {
        ResponseEntity<Object> response = service.getSettings();

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody());

        @SuppressWarnings("unchecked")
        Map<String, Object> body = (Map<String, Object>) response.getBody();
        assertThat(body).containsKey("settings");
        assertThat(body).containsKey("assetCategories");
        assertThat(body).containsKey("retireYear");
        assertThat(body).containsKey("years");

        @SuppressWarnings("unchecked")
        Map<String, Object> settings = (Map<String, Object>) body.get("settings");
        assertEquals(1985, settings.get("birthYear"));
        assertEquals(64, settings.get("retireAge"));
        assertEquals(2049, body.get("retireYear"));
    }

    @Test
    @DisplayName("saveSettings() doit mettre à jour les paramètres et valider l'état via getSettings()")
    void testSaveSettingsAndUpdateField() {
        Map<String, Object> updatePayload = Map.of(
                "field", "inflationRate",
                "value", new BigDecimal("0.025")
        );

        ResponseEntity<Void> saveResponse = service.saveSettings(updatePayload);
        assertEquals(HttpStatus.OK, saveResponse.getStatusCode());

        ResponseEntity<Object> getResponse = service.getSettings();
        assertEquals(HttpStatus.OK, getResponse.getStatusCode());

        @SuppressWarnings("unchecked")
        Map<String, Object> body = (Map<String, Object>) getResponse.getBody();
        assertNotNull(body);

        @SuppressWarnings("unchecked")
        Map<String, Object> settings = (Map<String, Object>) body.get("settings");
        assertEquals(new BigDecimal("0.025"), settings.get("inflationRate"));
    }

    @Test
    @DisplayName("SET-020 : un PATCH multi-owners écrit chaque famille et GET /settings les relit toutes")
    void testSettingsRoutedToEachOwner() {
        service.saveSettings(Map.of("settings", Map.of(
                "retireAge", 62,
                "childExitAge", 23,
                "pivotMode", "manual",
                "simulateUntilAge", 90,
                "inflationRate", new BigDecimal("0.03"),
                "goalSecureHorizonMonths", 18)));

        @SuppressWarnings("unchecked")
        Map<String, Object> settings = (Map<String, Object>) ((Map<String, Object>) service.getSettings().getBody())
                .get("settings");
        assertEquals(62, settings.get("retireAge"));
        assertEquals(23, settings.get("childExitAge"));
        assertEquals("manual", settings.get("pivotMode"));
        assertEquals(90, settings.get("simulateUntilAge"));
        assertEquals(new BigDecimal("0.03"), settings.get("inflationRate"));
        assertEquals(18, settings.get("goalSecureHorizonMonths"));
    }

    @Test
    @DisplayName("SET-020 : un champ inconnu est ignoré sans erreur")
    void testUnknownSettingIsIgnored() {
        ResponseEntity<Void> response = service.saveSettings(Map.of("field", "unknownField", "value", 1));

        assertEquals(HttpStatus.OK, response.getStatusCode());
    }

    @Test
    @DisplayName("Les seuils des objectifs sont routés vers le domaine Objectifs et restent exposés dans settings")
    void testObjectifsHorizonsRoutedThroughSettingsFacade() {
        ResponseEntity<Object> initial = service.getSettings();
        @SuppressWarnings("unchecked")
        Map<String, Object> initialSettings = (Map<String, Object>) ((Map<String, Object>) initial.getBody()).get("settings");
        assertThat(initialSettings).containsEntry("goalSecureHorizonMonths", null);
        assertThat(initialSettings).containsEntry("goalLiquidHorizonMonths", null);

        service.saveSettings(Map.of("field", "goalSecureHorizonMonths", "value", 18));
        service.saveSettings(Map.of("settings", Map.of("goalLiquidHorizonMonths", "6")));

        ResponseEntity<Object> updated = service.getSettings();
        @SuppressWarnings("unchecked")
        Map<String, Object> settings = (Map<String, Object>) ((Map<String, Object>) updated.getBody()).get("settings");
        assertEquals(18, settings.get("goalSecureHorizonMonths"));
        assertEquals(6, settings.get("goalLiquidHorizonMonths"));
        // Les autres paramètres ne sont pas affectés.
        assertEquals(1985, settings.get("birthYear"));
    }

    @Test
    @DisplayName("saveSettings() doit ajouter, modifier et supprimer des catégories d'actifs")
    void testSaveSettingsAssetCategoriesLifecycle() {
        // 1. Ajout d'une catégorie d'actif
        Map<String, Object> addRow = new HashMap<>();
        addRow.put("id", "ac_test");
        addRow.put("icon", "📈");
        addRow.put("name", "Actions Crypto");
        addRow.put("bucket", "growth");

        Map<String, Object> addPayload = Map.of(
                "action", "addAssetCategory",
                "row", addRow
        );

        ResponseEntity<Void> addResponse = service.saveSettings(addPayload);
        assertEquals(HttpStatus.OK, addResponse.getStatusCode());

        // Vérification de l'ajout
        ResponseEntity<Object> getAfterAdd = service.getSettings();
        @SuppressWarnings("unchecked")
        Map<String, Object> bodyAdd = (Map<String, Object>) getAfterAdd.getBody();
        assertNotNull(bodyAdd);

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> categoriesAdd = (List<Map<String, Object>>) bodyAdd.get("assetCategories");
        assertThat(categoriesAdd).extracting("name").contains("Actions Crypto");

        // 2. Modification de la catégorie
        Map<String, Object> updatePayload = Map.of(
                "action", "updateAssetCategory",
                "id", "ac_test",
                "field", "name",
                "value", "Actions & ETF"
        );

        service.saveSettings(updatePayload);

        ResponseEntity<Object> getAfterUpdate = service.getSettings();
        @SuppressWarnings("unchecked")
        Map<String, Object> bodyUpdate = (Map<String, Object>) getAfterUpdate.getBody();
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> categoriesUpdate = (List<Map<String, Object>>) bodyUpdate.get("assetCategories");
        assertThat(categoriesUpdate).extracting("name").contains("Actions & ETF");

        // 3. Suppression de la catégorie
        Map<String, Object> removePayload = Map.of(
                "action", "removeAssetCategory",
                "id", "ac_test"
        );

        service.saveSettings(removePayload);

        ResponseEntity<Object> getAfterRemove = service.getSettings();
        @SuppressWarnings("unchecked")
        Map<String, Object> bodyRemove = (Map<String, Object>) getAfterRemove.getBody();
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> categoriesRemove = (List<Map<String, Object>>) bodyRemove.get("assetCategories");
        assertThat(categoriesRemove).extracting("name").doesNotContain("Actions & ETF");
    }
}
