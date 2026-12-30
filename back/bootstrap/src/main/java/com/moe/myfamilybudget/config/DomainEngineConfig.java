package com.moe.myfamilybudget.config;

import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.moe.myfamilybudget.application.command.BankImportCommandService;
import com.moe.myfamilybudget.domain.analysis.calculation.AnalyseCalculationService;
import com.moe.myfamilybudget.domain.analysis.core.DefaultAnalyseCalculationService;
import com.moe.myfamilybudget.domain.bankconnection.core.ControlPanelClient;
import com.moe.myfamilybudget.domain.bankconnection.core.DefaultBankConsentService;
import com.moe.myfamilybudget.domain.bankconnection.core.DefaultBankOnboardingService;
import com.moe.myfamilybudget.domain.bankconnection.core.EnableBankingApiClient;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.moe.myfamilybudget.bankconnection.AesGcmSecretCipher;
import com.moe.myfamilybudget.bankconnection.EncryptedDatabaseOnboardingStore;
import com.moe.myfamilybudget.bankconnection.WorkspaceBankConnectionConsentRepository;
import com.moe.myfamilybudget.domain.bankconnection.core.FileOnboardingStore;
import com.moe.myfamilybudget.domain.bankconnection.core.KeyPairService;
import com.moe.myfamilybudget.domain.bankconnection.port.OnboardingStore;
import com.moe.myfamilybudget.domain.bankconnection.service.BankConsentService;
import com.moe.myfamilybudget.domain.bankconnection.service.BankOnboardingService;
import com.moe.myfamilybudget.domain.bankpointage.calculation.BankImportCalculationService;
import com.moe.myfamilybudget.domain.bankpointage.calculation.EnableBankingSyncService;
import com.moe.myfamilybudget.domain.bankpointage.calculation.EnableBankingSyncSettingsService;
import com.moe.myfamilybudget.domain.bankpointage.calculation.PointageCalculationService;
import com.moe.myfamilybudget.domain.bankpointage.core.DefaultBankImportCalculationService;
import com.moe.myfamilybudget.domain.bankpointage.core.DefaultPointageCalculationService;
import com.moe.myfamilybudget.domain.bankpointage.core.enablebanking.DefaultEnableBankingSyncService;
import com.moe.myfamilybudget.domain.bankpointage.core.enablebanking.DefaultEnableBankingSyncSettingsService;
import com.moe.myfamilybudget.domain.bankpointage.core.enablebanking.EnableBankingClient;
import com.moe.myfamilybudget.domain.bankpointage.core.enablebanking.EnableBankingConfig;
import com.moe.myfamilybudget.domain.bankpointage.port.AccountStore;
import com.moe.myfamilybudget.domain.bankpointage.port.EnableBankingAccountLinkStore;
import com.moe.myfamilybudget.domain.bankpointage.port.EnableBankingSyncSettingsStore;
import com.moe.myfamilybudget.domain.bankpointage.port.EnableBankingSyncStateStore;
import java.nio.file.Path;
import com.moe.myfamilybudget.domain.credit.calculation.LoanAdviceCalculationService;
import com.moe.myfamilybudget.domain.credit.calculation.LoanAdviceSettingsService;
import com.moe.myfamilybudget.domain.credit.core.DefaultLoanAdviceCalculationService;
import com.moe.myfamilybudget.domain.credit.core.DefaultLoanAdviceSettingsService;
import com.moe.myfamilybudget.domain.credit.port.LoanAdviceSettingsStore;
import com.moe.myfamilybudget.domain.market.calculation.MarketDataService;
import com.moe.myfamilybudget.domain.market.core.BdfMortgageRateClient;
import com.moe.myfamilybudget.domain.market.core.CdcRegulatedRatesClient;
import com.moe.myfamilybudget.domain.market.core.DefaultMarketDataService;
import com.moe.myfamilybudget.domain.market.core.EcbYieldCurveClient;
import com.moe.myfamilybudget.domain.market.port.MarketSnapshotStore;
import com.moe.myfamilybudget.domain.market.port.MortgageRateProvider;
import com.moe.myfamilybudget.domain.market.port.RegulatedRatesProvider;
import com.moe.myfamilybudget.domain.market.port.YieldCurveProvider;
import com.moe.myfamilybudget.domain.notifications.calculation.NotificationDispatchService;
import com.moe.myfamilybudget.domain.notifications.calculation.NotificationSettingsService;
import com.moe.myfamilybudget.domain.notifications.core.BalanceFloorRule;
import com.moe.myfamilybudget.domain.notifications.core.DebitThresholdRule;
import com.moe.myfamilybudget.domain.notifications.core.DefaultNotificationDispatchService;
import com.moe.myfamilybudget.domain.notifications.core.DefaultNotificationSettingsService;
import com.moe.myfamilybudget.domain.notifications.core.ObjectifReachableRule;
import com.moe.myfamilybudget.domain.notifications.core.channel.WebPushNotificationChannel;
import com.moe.myfamilybudget.domain.notifications.port.NotificationChannel;
import com.moe.myfamilybudget.domain.notifications.port.NotificationSentLogStore;
import com.moe.myfamilybudget.domain.notifications.port.NotificationSettingsStore;
import com.moe.myfamilybudget.domain.notifications.port.PushSubscriptionStore;
import com.moe.myfamilybudget.domain.retirement.calculation.RetirementCalculationService;
import com.moe.myfamilybudget.domain.retirement.core.DefaultRetirementCalculationService;
import com.moe.myfamilybudget.domain.tax.calculation.TaxCalculationService;
import com.moe.myfamilybudget.domain.tax.core.DefaultTaxCalculationService;
import com.moe.myfamilybudget.domain.treasury.calculation.TresorerieCalculationService;
import com.moe.myfamilybudget.domain.treasury.core.DefaultTresorerieCalculationService;
import com.moe.myfamilybudget.domain.wealth.calculation.PatrimoineProjectionService;
import com.moe.myfamilybudget.domain.wealth.calculation.PlacementEvolutionService;
import com.moe.myfamilybudget.domain.wealth.core.DefaultPatrimoineProjectionService;
import com.moe.myfamilybudget.domain.wealth.core.DefaultPlacementEvolutionService;

/**
 * Déclaration des beans Spring des moteurs de domaine extraits en modules Maven (MAVEN-020, MAVEN-040, MAVEN-080, MAVEN-090). SILO-180 : le dispatch, les paramètres et le canal Web Push du silo Notifications (dans
 * {@code notifications-core}) sont câblés ici ; le contrôle automatique après mutation du budget reste dans
 * {@code NotificationBudgetMutationListener}. SILO-170 : l'intégration Enable Banking du silo Banque
 * ({@code EnableBankingConfig}, {@code EnableBankingClient}, {@code DefaultEnableBankingSyncService}, dans
 * {@code bank-pointage-core}) est câblée ici avec les propriétés {@code myfamilybudget.enable-banking.*}. SILO-150 à SILO-159 : les moteurs Retraite, Fiscalité, Patrimoine,
 * Trésorerie, Banque/Pointage, Analyse et Crédit sont exposés sous leur interface ({@code retirement-api}, {@code tax-api},
 * {@code wealth-api}, {@code treasury-api}, {@code bank-pointage-api}, {@code analysis-api}, {@code credit-api}), leur implémentation vit dans
 * {@code retirement-core}, {@code tax-core}, {@code wealth-core}, {@code treasury-core}, {@code bank-pointage-core}
 * {@code analysis-core} et {@code credit-core}. Les trois règles de notification (SILO-158) implémentent
 * {@code NotificationRule} ({@code notifications-api}) et vivent dans {@code notifications-core}. Le silo Marché
 * (SILO-159) expose {@code MarketDataService} ({@code market-api}) ; ses clients HTTP et son implémentation vivent
 * dans {@code market-core} et reçoivent ici les propriétés {@code myfamilybudget.market-data.*}.
 *
 * <p>Les modules de domaine sont volontairement indépendants de Spring : leurs moteurs ne portent
 * plus {@code @Component}, c'est le composition root qui les expose comme beans.
 */
@Configuration(proxyBeanMethods = false)
public class DomainEngineConfig {

    @Bean
    public RetirementCalculationService retirementCalculationService() {
        return new DefaultRetirementCalculationService();
    }

    @Bean
    public TaxCalculationService taxCalculationService() {
        return new DefaultTaxCalculationService();
    }

    @Bean
    public PatrimoineProjectionService patrimoineProjectionService() {
        return new DefaultPatrimoineProjectionService();
    }

    @Bean
    public PlacementEvolutionService placementEvolutionService() {
        return new DefaultPlacementEvolutionService();
    }

    @Bean
    public TresorerieCalculationService tresorerieCalculationService() {
        return new DefaultTresorerieCalculationService();
    }

    @Bean
    public BankImportCalculationService bankImportCalculationService() {
        return new DefaultBankImportCalculationService();
    }

    @Bean
    public PointageCalculationService pointageCalculationService() {
        return new DefaultPointageCalculationService();
    }

    @Bean
    public AnalyseCalculationService analyseCalculationService() {
        return new DefaultAnalyseCalculationService();
    }

    @Bean
    public LoanAdviceCalculationService loanAdviceCalculationService() {
        return new DefaultLoanAdviceCalculationService();
    }

    @Bean
    public LoanAdviceSettingsService loanAdviceSettingsService(LoanAdviceSettingsStore store) {
        return new DefaultLoanAdviceSettingsService(store);
    }

    @Bean
    public DebitThresholdRule debitThresholdRule() {
        return new DebitThresholdRule();
    }

    @Bean
    public BalanceFloorRule balanceFloorRule() {
        return new BalanceFloorRule();
    }

    @Bean
    public ObjectifReachableRule objectifReachableRule() {
        return new ObjectifReachableRule();
    }

    @Bean
    public NotificationSettingsService notificationSettingsService(NotificationSettingsStore store) {
        return new DefaultNotificationSettingsService(store);
    }

    /**
     * Canal Web Push : se désactive silencieusement sans clés VAPID (propriétés
     * {@code myfamilybudget.notifications.push.*}).
     */
    @Bean
    public WebPushNotificationChannel webPushNotificationChannel(PushSubscriptionStore subscriptionStore,
            ObjectMapper objectMapper,
            @Value("${myfamilybudget.notifications.push.vapid-public-key:}") String vapidPublicKey,
            @Value("${myfamilybudget.notifications.push.vapid-private-key:}") String vapidPrivateKey,
            @Value("${myfamilybudget.notifications.push.vapid-subject:}") String vapidSubject) {
        return new WebPushNotificationChannel(subscriptionStore, objectMapper, vapidPublicKey, vapidPrivateKey,
                vapidSubject);
    }

    @Bean
    public NotificationDispatchService notificationDispatchService(DebitThresholdRule debitThresholdRule,
            BalanceFloorRule balanceFloorRule, ObjectifReachableRule objectifReachableRule,
            List<NotificationChannel> channels, NotificationSettingsService settingsService,
            NotificationSentLogStore sentLogStore) {
        return new DefaultNotificationDispatchService(debitThresholdRule, balanceFloorRule, objectifReachableRule,
                channels, settingsService, sentLogStore);
    }

    @Bean(initMethod = "init")
    public EnableBankingConfig enableBankingConfig(
            @Value("${myfamilybudget.enable-banking.application-id:}") String applicationId,
            @Value("${myfamilybudget.enable-banking.private-key-path:}") String privateKeyPath,
            @Value("${myfamilybudget.enable-banking.accounts:}") String accountsRaw,
            @Value("${myfamilybudget.enable-banking.api-base-url:https://api.enablebanking.com}") String apiBaseUrl,
            @Value("${myfamilybudget.enable-banking.timeout-seconds:15}") int timeoutSeconds) {
        return new EnableBankingConfig(applicationId, privateKeyPath, accountsRaw, apiBaseUrl, timeoutSeconds);
    }

    @Bean
    public EnableBankingClient enableBankingClient(EnableBankingConfig config) {
        return new EnableBankingClient(config);
    }

    /**
     * SILO-213 (lot B) : la synchronisation lit puis ecrit l'import bancaire par {@link BankImportCommandService}
     * (port {@code BankImportModifier}), qui prend le verrou du silo Banque/Pointage, ouvre la transaction et lit
     * l'import sous verrou : le silo ne porte ni lecteur ni ecrivain pour cette synchronisation.
     *
     * <p>CPT-06 (back/doc/architecture/35-backlog-comptes-courants-multiples.md) : {@code accountStore} permet
     * de sauter la synchronisation d'un compte Enable Banking rapproché (par libellé) d'un compte interne clos,
     * sans toucher au mapping uid -> dernière date comptabilisée.
     *
     * <p>CPT-07, reste à faire : {@code accountLinkStore} permet d'associer explicitement un compte Enable
     * Banking à un compte interne, indépendamment de toute égalité de libellé (écran « Connexion bancaire »
     * des Paramètres).
     */
    @Bean
    public EnableBankingSyncService enableBankingSyncService(EnableBankingConfig config, EnableBankingClient client,
            BankImportCommandService bankImportCommandService,
            EnableBankingSyncStateStore stateStore, BankImportCalculationService bankImportCalculationService,
            AccountStore accountStore, EnableBankingAccountLinkStore accountLinkStore) {
        return new DefaultEnableBankingSyncService(config, client, stateStore, bankImportCommandService,
                bankImportCalculationService, accountStore, accountLinkStore);
    }

    @Bean
    public EnableBankingSyncSettingsService enableBankingSyncSettingsService(EnableBankingSyncSettingsStore store) {
        return new DefaultEnableBankingSyncSettingsService(store);
    }

    @Bean
    public OnboardingStore onboardingStore(
            DeploymentProperties deploymentProperties,
            WorkspaceBankConnectionConsentRepository consentRepository,
            ObjectMapper objectMapper,
            @Value("${myfamilybudget.security.encryption-key:}") String encryptionKey,
            @Value("${myfamilybudget.enable-banking.application-id:}") String applicationId,
            @Value("${myfamilybudget.enable-banking.private-key-path:}") String privateKeyPath,
            @Value("${myfamilybudget.enable-banking.onboarding-dir:}") String onboardingDir) {
        if (deploymentProperties.getMode() == DeploymentMode.MULTI_USER) {
            AesGcmSecretCipher cipher = AesGcmSecretCipher.fromBase64(encryptionKey);
            Path keyPath = (privateKeyPath != null && !privateKeyPath.isBlank())
                    ? Path.of(privateKeyPath.trim())
                    : null;
            return new EncryptedDatabaseOnboardingStore(
                    consentRepository, cipher, objectMapper, applicationId, keyPath);
        }
        Path baseDir = (onboardingDir != null && !onboardingDir.isBlank())
                ? Path.of(onboardingDir.trim())
                : Path.of(System.getProperty("user.home"), ".myfamilybudget", "enable-banking");
        return new FileOnboardingStore(baseDir);
    }

    @Bean
    public BankOnboardingService bankOnboardingService(
            OnboardingStore onboardingStore,
            @Value("${myfamilybudget.enable-banking.application-id:}") String applicationId,
            @Value("${myfamilybudget.enable-banking.private-key-path:}") String privateKeyPath) {
        return new DefaultBankOnboardingService(
                new ControlPanelClient(),
                onboardingStore,
                new KeyPairService(),
                () -> DefaultBankOnboardingService.fromExternalConfig(applicationId, privateKeyPath));
    }

    @Bean
    public BankConsentService bankConsentService(
            OnboardingStore onboardingStore,
            BankOnboardingService bankOnboardingService) {
        EnableBankingApiClient apiClient = new EnableBankingApiClient(bankOnboardingService::resolveCredentials);
        return new DefaultBankConsentService(apiClient, onboardingStore, bankOnboardingService);
    }

    @Bean
    public RegulatedRatesProvider regulatedRatesProvider(
            @Value("${myfamilybudget.market-data.cdc.base-url:https://opendata.caissedesdepots.fr/api/explore/v2.1}") String baseUrl,
            @Value("${myfamilybudget.market-data.cdc.dataset:flux-et-taux-la-ldds-lep}") String dataset,
            @Value("${myfamilybudget.market-data.timeout-seconds:5}") int timeoutSeconds) {
        return new CdcRegulatedRatesClient(baseUrl, dataset, timeoutSeconds);
    }

    @Bean
    public MortgageRateProvider mortgageRateProvider(
            @Value("${myfamilybudget.market-data.bdf.base-url:https://webstat.banque-france.fr/api/explore/v2.1}") String baseUrl,
            @Value("${myfamilybudget.market-data.bdf.api-key:}") String apiKey,
            @Value("${myfamilybudget.market-data.bdf.mortgage-series-key:MIR1.M.FR.B.A22HR.A.5.A.2254U6.EUR.N}") String seriesKey,
            @Value("${myfamilybudget.market-data.timeout-seconds:5}") int timeoutSeconds) {
        return new BdfMortgageRateClient(baseUrl, apiKey, seriesKey, timeoutSeconds);
    }

    @Bean
    public YieldCurveProvider yieldCurveProvider(
            @Value("${myfamilybudget.market-data.ecb.base-url:https://data-api.ecb.europa.eu}") String baseUrl,
            @Value("${myfamilybudget.market-data.timeout-seconds:5}") int timeoutSeconds) {
        return new EcbYieldCurveClient(baseUrl, timeoutSeconds);
    }

    @Bean
    public MarketDataService marketDataService(RegulatedRatesProvider regulatedRatesProvider,
            MortgageRateProvider mortgageRateProvider, YieldCurveProvider yieldCurveProvider,
            MarketSnapshotStore store) {
        return new DefaultMarketDataService(regulatedRatesProvider, mortgageRateProvider, yieldCurveProvider, store);
    }
}
