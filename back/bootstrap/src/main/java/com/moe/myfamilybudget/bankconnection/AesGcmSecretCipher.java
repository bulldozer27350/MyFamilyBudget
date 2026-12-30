package com.moe.myfamilybudget.bankconnection;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Objects;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Chiffrement authentifié {@code AES-256-GCM} pour les secrets par Workspace stockés en base
 * (ex. jetons de consentement Enable Banking).
 *
 * <p>La clé maître est injectée depuis l'environnement ({@code MFB_ENCRYPTION_KEY}, Base64 de 32 octets)
 * et n'est jamais stockée en base de données. Chaque chiffrement génère un IV aléatoire de 12 octets.</p>
 */
public final class AesGcmSecretCipher {

    private static final String ALGORITHM = "AES";
    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final int KEY_BYTES = 32;
    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;

    private final SecretKey key;
    private final SecureRandom random = new SecureRandom();

    public AesGcmSecretCipher(byte[] keyBytes) {
        Objects.requireNonNull(keyBytes, "La clé maître de chiffrement est obligatoire.");
        if (keyBytes.length != KEY_BYTES) {
            throw new IllegalArgumentException(
                    "La clé maître AES-256 doit faire exactement 32 octets (reçu : " + keyBytes.length + ").");
        }
        this.key = new SecretKeySpec(keyBytes.clone(), ALGORITHM);
    }

    public static AesGcmSecretCipher fromBase64(String base64Key) {
        if (base64Key == null || base64Key.isBlank()) {
            throw new IllegalArgumentException(
                    "La variable d'environnement MFB_ENCRYPTION_KEY (clé Base64 de 32 octets) est absente ou vide.");
        }
        byte[] decoded = Base64.getDecoder().decode(base64Key.trim());
        return new AesGcmSecretCipher(decoded);
    }

    public String encrypt(String plaintext) {
        Objects.requireNonNull(plaintext, "plaintext est obligatoire");
        try {
            byte[] iv = new byte[IV_BYTES];
            random.nextBytes(iv);
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
            byte[] ciphertext = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
            ByteBuffer buffer = ByteBuffer.allocate(IV_BYTES + ciphertext.length);
            buffer.put(iv);
            buffer.put(ciphertext);
            return Base64.getEncoder().encodeToString(buffer.array());
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Échec du chiffrement AES-256-GCM", ex);
        }
    }

    public String decrypt(String encoded) {
        Objects.requireNonNull(encoded, "encoded est obligatoire");
        try {
            byte[] payload = Base64.getDecoder().decode(encoded);
            if (payload.length <= IV_BYTES) {
                throw new IllegalArgumentException("Donnée chiffrée invalide (trop courte).");
            }
            ByteBuffer buffer = ByteBuffer.wrap(payload);
            byte[] iv = new byte[IV_BYTES];
            buffer.get(iv);
            byte[] ciphertext = new byte[buffer.remaining()];
            buffer.get(ciphertext);
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
            byte[] plaintext = cipher.doFinal(ciphertext);
            return new String(plaintext, StandardCharsets.UTF_8);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Échec du déchiffrement AES-256-GCM", ex);
        }
    }
}
