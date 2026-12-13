package com.moe.myfamilybudget.config;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/**
 * Génère au premier démarrage un certificat auto-signé pour {@code localhost}
 * (format PKCS#12) via {@code keytool} du JDK, afin d'alimenter le connecteur
 * HTTPS local dédié au callback OAuth/DSP2 d'Enable Banking (port 8443 par
 * défaut), sans impacter le port HTTP principal (8080).
 */
final class LocalTlsBootstrap {

    static final String KEYSTORE_PASSWORD = "localhost-mfb";
    static final String KEY_ALIAS = "localhost";

    private LocalTlsBootstrap() {
    }

    static Path ensureKeystore() {
        Path homeDir = Path.of(System.getProperty("user.home"), ".myfamilybudget", "enable-banking");
        Path keystorePath = homeDir.resolve("localhost-https.p12");

        if (Files.exists(keystorePath)) {
            return keystorePath;
        }

        try {
            Files.createDirectories(homeDir);

            boolean isWindows = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
            Path keytool = Path.of(System.getProperty("java.home"), "bin", isWindows ? "keytool.exe" : "keytool");

            ProcessBuilder processBuilder = new ProcessBuilder(
                    keytool.toString(),
                    "-genkeypair",
                    "-alias", KEY_ALIAS,
                    "-keyalg", "RSA",
                    "-keysize", "2048",
                    "-validity", "3650",
                    "-keystore", keystorePath.toString(),
                    "-storetype", "PKCS12",
                    "-storepass", KEYSTORE_PASSWORD,
                    "-dname", "CN=localhost",
                    "-ext", "SAN=dns:localhost,ip:127.0.0.1")
                    .redirectErrorStream(true);

            Process process = processBuilder.start();
            String output = new String(process.getInputStream().readAllBytes());
            int exitCode = process.waitFor();

            if (exitCode != 0) {
                throw new IllegalStateException(
                        "Échec de génération du certificat local (keytool, code " + exitCode + ") : " + output);
            }
        } catch (IOException e) {
            throw new IllegalStateException("Impossible de générer le certificat HTTPS local : " + e.getMessage(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Génération du certificat HTTPS local interrompue", e);
        }

        return keystorePath;
    }
}
