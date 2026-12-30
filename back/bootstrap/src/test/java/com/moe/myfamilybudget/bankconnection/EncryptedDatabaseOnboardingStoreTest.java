package com.moe.myfamilybudget.bankconnection;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.moe.myfamilybudget.domain.bankconnection.model.ConnectedAccount;
import com.moe.myfamilybudget.domain.bankconnection.model.LastAspspSelection;
import com.moe.myfamilybudget.infra.jpa.workspace.WorkspaceContext;

class EncryptedDatabaseOnboardingStoreTest {

    private static final String TEST_KEY_B64 = Base64.getEncoder()
            .encodeToString("0123456789abcdef0123456789abcdef".getBytes(StandardCharsets.UTF_8));

    @Test
    @DisplayName("AesGcmSecretCipher chiffre et déchiffre avec IV aléatoire")
    void cipherRoundTripAndRandomIv() {
        AesGcmSecretCipher cipher = AesGcmSecretCipher.fromBase64(TEST_KEY_B64);

        String c1 = cipher.encrypt("secret-token");
        String c2 = cipher.encrypt("secret-token");

        assertThat(c1).isNotEqualTo(c2);
        assertThat(cipher.decrypt(c1)).isEqualTo("secret-token");
        assertThat(cipher.decrypt(c2)).isEqualTo("secret-token");
    }

    @Test
    @DisplayName("AesGcmSecretCipher rejette une clé absente ou de mauvaise taille")
    void cipherRejectsInvalidKey() {
        assertThatThrownBy(() -> AesGcmSecretCipher.fromBase64("  "))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new AesGcmSecretCipher(new byte[16]))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("Isole et chiffre les consentements Enable Banking par Workspace")
    void isolatesEncryptedConsentsByWorkspace() throws Exception {
        Map<UUID, WorkspaceBankConnectionConsentEntity> db = new HashMap<>();
        WorkspaceBankConnectionConsentRepository repo = Mockito.mock(WorkspaceBankConnectionConsentRepository.class);
        Mockito.when(repo.findByWorkspaceId(Mockito.any())).thenAnswer(inv -> Optional.ofNullable(db.get(inv.getArgument(0))));
        Mockito.when(repo.save(Mockito.any())).thenAnswer(inv -> {
            WorkspaceBankConnectionConsentEntity e = inv.getArgument(0);
            db.put(e.getWorkspaceId(), e);
            return e;
        });

        AesGcmSecretCipher cipher = AesGcmSecretCipher.fromBase64(TEST_KEY_B64);
        EncryptedDatabaseOnboardingStore store = new EncryptedDatabaseOnboardingStore(
                repo, cipher, new ObjectMapper(), "app-instance", null);

        UUID wsA = UUID.randomUUID();
        UUID wsB = UUID.randomUUID();

        WorkspaceContext.callInWorkspace(wsA, () -> {
            store.saveAccounts(List.of(new ConnectedAccount("Compte A", "uid-a")));
            store.saveLastAspsp(new LastAspspSelection("Boursorama", "FR"));
            return null;
        });

        // Les données stockées en base ne contiennent jamais le texte en clair
        assertThat(db.get(wsA).getEncryptedAccounts()).doesNotContain("uid-a").doesNotContain("Compte A");

        WorkspaceContext.runInWorkspace(wsB, () -> {
            assertThat(store.loadAccounts()).isEmpty();
            assertThat(store.loadLastAspsp()).isEmpty();
        });

        WorkspaceContext.runInWorkspace(wsA, () -> {
            assertThat(store.loadAccounts()).containsExactly(new ConnectedAccount("Compte A", "uid-a"));
            assertThat(store.loadLastAspsp()).contains(new LastAspspSelection("Boursorama", "FR"));
        });
    }
}
