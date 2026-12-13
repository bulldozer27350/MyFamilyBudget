package com.moe.myfamilybudget.config;

import com.moe.myfamilybudget.domain.bankconnection.model.BankConsentResult;
import com.moe.myfamilybudget.domain.bankconnection.model.ConnectedAccount;
import com.moe.myfamilybudget.domain.bankpointage.calculation.EnableBankingSyncSettingsService;
import com.moe.myfamilybudget.domain.bankpointage.core.enablebanking.EnableBankingConfig;
import com.moe.myfamilybudget.web.service.EnableBankingRuntimePort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Adaptateur d'exécution EB-06 : après un consentement bancaire réussi,
 * reconfigure {@link EnableBankingConfig} à chaud en mémoire, écrit la clé
 * privée dans {@code secrets/enable-banking/private_key.pem} et met à jour
 * {@code ./.env} dans le répertoire d'installation courant, puis enregistre
 * l'échéance de 90 jours du consentement DSP2 (EB-08).
 */
@Component
public class LocalEnableBankingRuntimeAdapter implements EnableBankingRuntimePort {

    private static final Logger log = LoggerFactory.getLogger(LocalEnableBankingRuntimeAdapter.class);

    private static final String KEY_APPLICATION_ID = "MYFAMILYBUDGET_ENABLE_BANKING_APPLICATION_ID";
    private static final String KEY_PRIVATE_KEY_PATH = "MYFAMILYBUDGET_ENABLE_BANKING_PRIVATE_KEY_PATH";
    private static final String KEY_ACCOUNTS = "MYFAMILYBUDGET_ENABLE_BANKING_ACCOUNTS";

    private final EnableBankingConfig enableBankingConfig;
    private final EnableBankingSyncSettingsService syncSettingsService;
    private final Path installDir;

    @Autowired
    public LocalEnableBankingRuntimeAdapter(
            EnableBankingConfig enableBankingConfig,
            EnableBankingSyncSettingsService syncSettingsService) {
        this(enableBankingConfig, syncSettingsService, Path.of("."));
    }

    LocalEnableBankingRuntimeAdapter(
            EnableBankingConfig enableBankingConfig,
            EnableBankingSyncSettingsService syncSettingsService,
            Path installDir) {
        this.enableBankingConfig = enableBankingConfig;
        this.syncSettingsService = syncSettingsService;
        this.installDir = installDir;
    }

    @Override
    public void applyConsentResult(BankConsentResult result) {
        String applicationId = result.credentials().applicationId();
        String accountsValue = result.accounts().stream()
                .map(ConnectedAccount::asConfigEntry)
                .collect(Collectors.joining(";"));

        Path privateKeyFile = writeSecretsAndEnv(applicationId, result.privateKeyPem(), accountsValue);
        enableBankingConfig.reconfigure(applicationId, privateKeyFile.toAbsolutePath().toString(), accountsValue);
        syncSettingsService.recordConsentExpiresAt(Instant.now().plus(90, ChronoUnit.DAYS));
    }

    private Path writeSecretsAndEnv(String applicationId, String privateKeyPem, String accountsValue) {
        try {
            Path secretsDir = installDir.resolve("secrets").resolve("enable-banking");
            Files.createDirectories(secretsDir);
            Path privateKeyFile = secretsDir.resolve("private_key.pem");
            Files.writeString(privateKeyFile, privateKeyPem, StandardCharsets.UTF_8);

            Path envFile = installDir.resolve(".env");
            updateEnvFile(envFile, Map.of(
                    KEY_APPLICATION_ID, applicationId,
                    KEY_PRIVATE_KEY_PATH, privateKeyFile.toAbsolutePath().toString(),
                    KEY_ACCOUNTS, accountsValue));

            log.info("Configuration Enable Banking écrite dans {} et {}",
                    envFile.toAbsolutePath(), privateKeyFile.toAbsolutePath());
            return privateKeyFile;
        } catch (IOException e) {
            throw new IllegalStateException(
                    "Impossible d'écrire la configuration Enable Banking dans le répertoire courant : "
                            + e.getMessage(),
                    e);
        }
    }

    static void updateEnvFile(Path envFile, Map<String, String> values) throws IOException {
        List<String> existingLines = Files.isReadable(envFile)
                ? Files.readAllLines(envFile, StandardCharsets.UTF_8)
                : List.of();

        Map<String, String> remaining = new LinkedHashMap<>(values);
        List<String> result = new ArrayList<>();

        for (String line : existingLines) {
            String key = keyOf(line);
            if (key != null && remaining.containsKey(key)) {
                result.add(key + "=" + remaining.remove(key));
            } else {
                result.add(line);
            }
        }

        for (Map.Entry<String, String> entry : remaining.entrySet()) {
            result.add(entry.getKey() + "=" + entry.getValue());
        }

        String content = String.join(System.lineSeparator(), result) + System.lineSeparator();
        Files.writeString(envFile, content, StandardCharsets.UTF_8);
    }

    private static String keyOf(String line) {
        String trimmed = line.strip();
        if (trimmed.isEmpty() || trimmed.startsWith("#")) {
            return null;
        }
        int separator = trimmed.indexOf('=');
        return separator > 0 ? trimmed.substring(0, separator).strip() : null;
    }
}
