package com.moe.myfamilybudget.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Charge un fichier {@code .env} "a la Docker" (une variable par ligne,
 * {@code CLE=VALEUR}, lignes vides et commencant par {@code #} ignorees)
 * pour les installations qui ne passent pas par Docker Compose --
 * distribution portable Windows/Linux (MyFamilyBudget.bat / .sh).
 *
 * <p>Docker Compose lit deja son propre {@code .env} tout seul (dans le
 * repertoire ou {@code docker-compose} est invoque) pour renseigner la
 * section {@code environment:} du conteneur ; ce fichier n'existe pas a
 * l'interieur du conteneur lui-meme, donc ce chargeur n'y trouve rien a
 * faire et peut etre appele sans condition de profil.</p>
 *
 * <p>Repertoire recherche : {@code ./.env}, c'est-a-dire a cote de
 * {@code MyFamilyBudget.jar}/{@code .bat}/{@code .sh} -- le meme repertoire
 * de travail que {@code ./data} (voir {@code spring.datasource.url}), pour
 * rester coherent avec la convention deja en place dans la distribution
 * portable.</p>
 *
 * <p>Priorite : une variable d'environnement systeme REELLE (deja definie
 * avant le lancement du processus) reste prioritaire sur la meme cle lue
 * dans ce fichier -- seules les cles absentes de l'environnement systeme
 * sont completees a partir du fichier, exactement comme un {@code .env}
 * Docker Compose ne remplace jamais une variable deja exportee par le
 * shell.</p>
 */
public final class DotEnvLoader {

    private static final Path DEFAULT_FILE = Path.of(".env");

    private DotEnvLoader() {
    }

    /** Charge {@code ./.env} s'il existe ; ne fait rien sinon (cas Docker). */
    public static void applyIfPresent() {
        applyIfPresent(DEFAULT_FILE);
    }

    public static void applyIfPresent(Path file) {
        if (!Files.isReadable(file)) {
            return;
        }
        try {
            for (String rawLine : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                applyLine(rawLine);
            }
        } catch (IOException e) {
            System.err.println("[.env] Lecture de " + file.toAbsolutePath() + " impossible (" + e.getMessage()
                    + ") : variables ignorees, demarrage poursuivi.");
        }
    }

    private static void applyLine(String rawLine) {
        String line = rawLine.strip();
        if (line.isEmpty() || line.startsWith("#")) {
            return;
        }
        int separator = line.indexOf('=');
        if (separator <= 0) {
            return;
        }
        String key = line.substring(0, separator).strip();
        String value = unquote(line.substring(separator + 1).strip());

        // Une variable d'environnement systeme deja definie reste prioritaire
        // ("facon Docker") : on ne complete que ce qui manque, via une
        // propriete systeme Java (resolue par Spring exactement comme une
        // variable d'environnement pour ${CLE:...} dans application.yml).
        if (System.getenv(key) == null) {
            System.setProperty(key, value);
        }
    }

    private static String unquote(String value) {
        if (value.length() >= 2
                && ((value.startsWith("\"") && value.endsWith("\""))
                        || (value.startsWith("'") && value.endsWith("'")))) {
            return value.substring(1, value.length() - 1);
        }
        return value;
    }
}
