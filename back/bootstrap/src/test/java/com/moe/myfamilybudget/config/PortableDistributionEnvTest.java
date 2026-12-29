package com.moe.myfamilybudget.config;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Vérifie que la distribution portable embarque un fichier {@code .env} minimal
 * configurant {@code MYFAMILYBUDGET_DEPLOYMENT_MODE=SINGLE_USER} sans secret (DEP-001, CFG-002).
 */
class PortableDistributionEnvTest {

    private static final Path PORTABLE_ENV = Path.of("src/assembly/portable.env");
    private static final Path ASSEMBLY_DESCRIPTOR = Path.of("src/assembly/portable-distribution.xml");
    private static final Path TARGET_DIR = Path.of("target");
    private static final String EXPECTED_LINE = "MYFAMILYBUDGET_DEPLOYMENT_MODE=SINGLE_USER";

    @Test
    void portableEnvContainsOnlySingleUserModeWithoutSecrets() throws IOException {
        assertTrue(Files.exists(PORTABLE_ENV), "src/assembly/portable.env doit exister");
        String content = Files.readString(PORTABLE_ENV, StandardCharsets.UTF_8);
        assertSingleUserEnvWithoutSecrets(content);
    }

    @Test
    void assemblyDescriptorPackagesPortableEnvAsDotEnv() throws IOException {
        String xml = Files.readString(ASSEMBLY_DESCRIPTOR, StandardCharsets.UTF_8);
        assertTrue(xml.contains("src/assembly/portable.env"),
                "portable-distribution.xml doit référencer src/assembly/portable.env");
        assertTrue(xml.contains("<destName>.env</destName>"),
                "portable-distribution.xml doit copier portable.env vers .env");
    }

    @Test
    void packagedZipContainsSingleUserDotEnvWhenBuilt() throws IOException {
        if (!Files.isDirectory(TARGET_DIR)) {
            return;
        }
        List<Path> zips;
        try (Stream<Path> stream = Files.list(TARGET_DIR)) {
            zips = stream
                    .filter(p -> p.getFileName().toString().startsWith("MyFamilyBudget-")
                            && p.getFileName().toString().endsWith(".zip"))
                    .toList();
        }
        for (Path zipPath : zips) {
            try (ZipFile zip = new ZipFile(zipPath.toFile(), StandardCharsets.UTF_8)) {
                ZipEntry entry = zip.getEntry("MyFamilyBudget/.env");
                assertNotNull(entry, zipPath + " doit contenir MyFamilyBudget/.env");
                try (InputStream in = zip.getInputStream(entry)) {
                    String content = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                    assertSingleUserEnvWithoutSecrets(content);
                }
            }
        }
    }

    private static void assertSingleUserEnvWithoutSecrets(String content) {
        List<String> effectiveLines = content.lines()
                .map(String::strip)
                .filter(line -> !line.isEmpty() && !line.startsWith("#"))
                .toList();
        assertEquals(List.of(EXPECTED_LINE), effectiveLines,
                "Le .env portable ne doit contenir que " + EXPECTED_LINE);
        String lower = content.toLowerCase();
        assertFalse(lower.contains("password"), "Le .env portable ne doit contenir aucun mot de passe");
        assertFalse(lower.contains("token"), "Le .env portable ne doit contenir aucun token");
    }
}
