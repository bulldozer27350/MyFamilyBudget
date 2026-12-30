package com.moe.myfamilybudget.bankconnection;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.moe.myfamilybudget.domain.bankconnection.model.BankConnectionCredentials;
import com.moe.myfamilybudget.domain.bankconnection.model.ConnectedAccount;
import com.moe.myfamilybudget.domain.bankconnection.model.LastAspspSelection;
import com.moe.myfamilybudget.domain.bankconnection.port.OnboardingStore;
import com.moe.myfamilybudget.infra.jpa.workspace.WorkspaceContext;

/**
 * Implémentation {@link OnboardingStore} pour le mode {@code MULTI_USER} (Option A) :
 * <ul>
 *   <li>l'application Enable Banking ({@code appId} + {@code privateKeyPath}) est unique pour
 *       l'instance et fournie par l'environnement (jamais modifiable par un utilisateur) ;</li>
 *   <li>les consentements, comptes connectés et derniers choix ASPSP sont propres à chaque
 *       Workspace, stockés en base avec {@code workspace_id} + RLS et chiffrés en
 *       {@code AES-256-GCM} via {@link AesGcmSecretCipher}.</li>
 * </ul>
 */
public class EncryptedDatabaseOnboardingStore implements OnboardingStore {

    private final WorkspaceBankConnectionConsentRepository repository;
    private final AesGcmSecretCipher cipher;
    private final ObjectMapper objectMapper;
    private final String instanceAppId;
    private final Path instancePrivateKeyPath;

    public EncryptedDatabaseOnboardingStore(WorkspaceBankConnectionConsentRepository repository,
                                            AesGcmSecretCipher cipher,
                                            ObjectMapper objectMapper,
                                            String instanceAppId,
                                            Path instancePrivateKeyPath) {
        this.repository = repository;
        this.cipher = cipher;
        this.objectMapper = objectMapper;
        this.instanceAppId = instanceAppId;
        this.instancePrivateKeyPath = instancePrivateKeyPath;
    }

    @Override
    public void saveCpAuth(Map<String, Object> authData) throws IOException {
        WorkspaceBankConnectionConsentEntity entity = loadOrCreate();
        entity.setEncryptedCpAuth(cipher.encrypt(objectMapper.writeValueAsString(authData)));
        entity.setUpdatedAt(Instant.now());
        repository.save(entity);
    }

    @Override
    public Optional<Map<String, Object>> loadCpAuth() {
        return findCurrent()
                .map(WorkspaceBankConnectionConsentEntity::getEncryptedCpAuth)
                .filter(s -> s != null && !s.isBlank())
                .flatMap(this::decryptJsonMap);
    }

    @Override
    public void savePrivateKeyPem(String pem) {
        throw new UnsupportedOperationException(
                "En mode MULTI_USER, la clé privée Enable Banking est gérée au niveau de l'instance (MFB/env).");
    }

    @Override
    public Optional<String> loadPrivateKeyPem() {
        if (instancePrivateKeyPath == null || !Files.exists(instancePrivateKeyPath)) {
            return Optional.empty();
        }
        try {
            return Optional.of(Files.readString(instancePrivateKeyPath));
        } catch (IOException ex) {
            return Optional.empty();
        }
    }

    @Override
    public void saveApplication(String appId, String name, String environment, List<String> redirectUrls) {
        throw new UnsupportedOperationException(
                "En mode MULTI_USER, l'application Enable Banking est configurée au niveau de l'instance.");
    }

    @Override
    public boolean hasApplication() {
        return instanceAppId != null && !instanceAppId.isBlank()
                && instancePrivateKeyPath != null && Files.exists(instancePrivateKeyPath);
    }

    @Override
    public Optional<Map<String, Object>> loadApplication() {
        if (!hasApplication()) {
            return Optional.empty();
        }
        Map<String, Object> app = new LinkedHashMap<>();
        app.put("appId", instanceAppId);
        return Optional.of(app);
    }

    @Override
    public Optional<BankConnectionCredentials> loadApplicationCredentials() {
        if (!hasApplication()) {
            return Optional.empty();
        }
        return Optional.of(new BankConnectionCredentials(instanceAppId, instancePrivateKeyPath));
    }

    @Override
    public void saveAccounts(List<ConnectedAccount> accounts) throws IOException {
        WorkspaceBankConnectionConsentEntity entity = loadOrCreate();
        List<Map<String, String>> raw = accounts.stream()
                .map(a -> Map.of("label", a.label(), "uid", a.uid()))
                .toList();
        entity.setEncryptedAccounts(cipher.encrypt(objectMapper.writeValueAsString(raw)));
        entity.setUpdatedAt(Instant.now());
        repository.save(entity);
    }

    @Override
    public List<ConnectedAccount> loadAccounts() {
        return findCurrent()
                .map(WorkspaceBankConnectionConsentEntity::getEncryptedAccounts)
                .filter(s -> s != null && !s.isBlank())
                .map(encoded -> {
                    try {
                        List<Map<String, String>> raw = objectMapper.readValue(
                                cipher.decrypt(encoded), new TypeReference<>() {
                                });
                        return raw.stream()
                                .filter(m -> m.get("uid") != null && !m.get("uid").isBlank())
                                .map(m -> new ConnectedAccount(m.getOrDefault("label", "Compte"), m.get("uid")))
                                .toList();
                    } catch (IOException ex) {
                        return List.<ConnectedAccount>of();
                    }
                })
                .orElse(List.of());
    }

    @Override
    public void saveLastAspsp(LastAspspSelection selection) throws IOException {
        WorkspaceBankConnectionConsentEntity entity = loadOrCreate();
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("aspspName", selection.aspspName());
        data.put("aspspCountry", selection.aspspCountry());
        entity.setEncryptedLastAspsp(cipher.encrypt(objectMapper.writeValueAsString(data)));
        entity.setUpdatedAt(Instant.now());
        repository.save(entity);
    }

    @Override
    public Optional<LastAspspSelection> loadLastAspsp() {
        return findCurrent()
                .map(WorkspaceBankConnectionConsentEntity::getEncryptedLastAspsp)
                .filter(s -> s != null && !s.isBlank())
                .flatMap(this::decryptJsonMap)
                .map(data -> {
                    Object name = data.get("aspspName");
                    if (name == null || String.valueOf(name).isBlank()) {
                        return null;
                    }
                    Object country = data.get("aspspCountry");
                    String effectiveCountry = (country == null || String.valueOf(country).isBlank())
                            ? "FR"
                            : String.valueOf(country);
                    return new LastAspspSelection(String.valueOf(name), effectiveCountry);
                });
    }

    @Override
    public void clear() {
        UUID workspaceId = WorkspaceContext.requireCurrentWorkspaceId();
        repository.deleteByWorkspaceId(workspaceId);
    }

    private Optional<WorkspaceBankConnectionConsentEntity> findCurrent() {
        UUID workspaceId = WorkspaceContext.requireCurrentWorkspaceId();
        return repository.findByWorkspaceId(workspaceId);
    }

    private WorkspaceBankConnectionConsentEntity loadOrCreate() {
        UUID workspaceId = WorkspaceContext.requireCurrentWorkspaceId();
        return repository.findByWorkspaceId(workspaceId)
                .orElseGet(() -> {
                    WorkspaceBankConnectionConsentEntity created = new WorkspaceBankConnectionConsentEntity();
                    created.setWorkspaceId(workspaceId);
                    return created;
                });
    }

    private Optional<Map<String, Object>> decryptJsonMap(String encoded) {
        try {
            return Optional.of(objectMapper.readValue(cipher.decrypt(encoded), new TypeReference<>() {
            }));
        } catch (IOException ex) {
            return Optional.empty();
        }
    }
}
