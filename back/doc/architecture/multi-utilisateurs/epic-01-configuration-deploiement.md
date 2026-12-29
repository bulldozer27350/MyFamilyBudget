# EPIC-01 — Configuration de déploiement et secrets

**Statut global :** ✅ Terminée (TS-01.1 à TS-01.5 implémentées, 14/14 tests EPIC-01 verts)
**Dépôt cible :** `MyFamilyBudget`
**Exigences couvertes :** `DEP-001` à `DEP-004`, `CFG-001`, `CFG-002`
**Scope Conventional Commits :** `config`, `deploy`
**Documents de référence :**
- [36-backlog-multi-utilisateurs-mfb.md](../36-backlog-multi-utilisateurs-mfb.md) (v4)
- [37-decoupage-epics-multi-utilisateurs.md](../37-decoupage-epics-multi-utilisateurs.md) (v3)

> **Note de localisation des dépôts :** les dépôts de domaine (`myfamilybudget-domain-*`) sont situés dans `D:\Depots\MyFamilyBudgetApplication\back`. Le futur dépôt `myfamilybudget-domain-identity` sera également créé dans ce dossier et ajouté au `pom.xml` agrégateur présent à sa racine.

## 1. Décisions actées pour EPIC-01 (29/12/2026)

| # | Sujet | Décision retenue |
|---|---|---|
| Q1 | Convention de nommage | `myfamilybudget.deployment.mode` (propriété Spring) et `MYFAMILYBUDGET_DEPLOYMENT_MODE` (variable d'environnement), alignées sur le préfixe déjà utilisé dans `application.yml` et `.env.example`. |
| Q2 | Mode absent / vide / inconnu | **Fail-fast systématique** dans tous les profils (aucun défaut implicite, aucun basculement silencieux). La distribution portable (`zip` / `tar.gz`) embarque un fichier `.env` minimal contenant `MYFAMILYBUDGET_DEPLOYMENT_MODE=SINGLE_USER` (sans aucun secret), et un test automatique vérifie sa présence et sa valeur dans l'archive construite. |
| Q3 | Diagnostics non sensibles | Ajout de `spring-boot-starter-actuator` avec exposition minimale (`health`, `info`) et contribution du mode de déploiement actif dans `/actuator/info`, sans exposer d'environnement ni de secret. |
| Q4 | Emplacement du suivi | Un répertoire dédié `back/doc/architecture/multi-utilisateurs/` contenant un fichier de suivi par Epic. |
| Q5 | Couple `MULTI_USER` + H2 | Refusé au démarrage (fail-fast avec message explicite demandant PostgreSQL), sauf sous le profil Spring `test`. La console H2 est désactivée dès que `MULTI_USER` est actif. |

## 2. User Stories

| ID | User Story | Exigences couvertes | Statut |
|---|---|---|---|
| **US-01.1** | En tant qu'exploitant, je veux définir le mode de déploiement (`SINGLE_USER` / `MULTI_USER`) par configuration externe (`MYFAMILYBUDGET_DEPLOYMENT_MODE` / `myfamilybudget.deployment.mode`), avec validation stricte au démarrage et refus immédiat si la valeur est absente, vide ou inconnue. | `DEP-001`, `CFG-001` | ✅ Terminée (TS-01.1) |
| **US-01.2** | En tant qu'exploitant, je veux consulter le mode de déploiement actif via les informations de diagnostic non sensibles (`GET /actuator/info`) et dans les logs de démarrage, sans exposer aucun secret ni endpoint Actuator sensible. | `DEP-001`, `CFG-002` | ✅ Terminée (TS-01.3) |
| **US-01.3** | En tant que développeur ou exploitant, je veux garantir la compatibilité entre mode de déploiement et moteur de base de données (`SINGLE_USER` + H2, `SINGLE_USER` + PostgreSQL, `MULTI_USER` + PostgreSQL), refuser `MULTI_USER` + H2 hors profil `test`, et empêcher toute activation de la console H2 en `MULTI_USER`. | `DEP-002`, `DEP-003`, `DEP-004` | ✅ Terminée (TS-01.2) |
| **US-01.4** | En tant qu'exploitant Docker ou utilisateur portable, je veux disposer d'une distribution portable livrée avec un `.env` minimal (`SINGLE_USER`) vérifié par test automatique, d'une configuration Docker (`docker-compose.yml`, `docker-compose.prod.yml`) transmettant le mode sans secret dans l'image, et d'un `.env.example` documentant les variables sans secret réel. | `CFG-001`, `CFG-002` | ✅ Terminée (TS-01.4, TS-01.5) |

## 3. Technical Stories

### TS-01.1 — Mode de déploiement et validation fail-fast avant initialisation (US-01.1)
- **Statut :** ✅ Terminé
- **Commit prévu :** `feat(config): ajoute le mode de déploiement avec validation fail-fast`
- **Fichiers à créer / modifier :**
  - `back/bootstrap/src/main/java/com/moe/myfamilybudget/config/DeploymentMode.java`
  - `back/bootstrap/src/main/java/com/moe/myfamilybudget/config/DeploymentProperties.java`
  - `back/bootstrap/src/main/java/com/moe/myfamilybudget/config/DeploymentModeEnvironmentPostProcessor.java`
  - `back/bootstrap/src/main/resources/META-INF/spring.factories`
  - `back/bootstrap/src/main/resources/application.yml`
  - `back/bootstrap/src/test/resources/application.yml`
  - `back/bootstrap/src/test/java/com/moe/myfamilybudget/config/DeploymentModeEnvironmentPostProcessorTest.java`
- **Spécification technique :**
  - `DeploymentMode` : enum `SINGLE_USER`, `MULTI_USER`, avec méthode statique `parse(String rawValue)` qui refuse `null`, chaîne vide/blanche ou toute valeur différente de `SINGLE_USER` / `MULTI_USER` (sensible à la casse, trim léger non toléré si vide) en levant `IllegalStateException` explicite mentionnant `MYFAMILYBUDGET_DEPLOYMENT_MODE` et les valeurs autorisées.
  - `DeploymentProperties` : `@ConfigurationProperties(prefix = "myfamilybudget.deployment")` exposant `DeploymentMode mode` (accessible en bean Spring dans le reste de l'application).
  - `DeploymentModeEnvironmentPostProcessor` : implémente `EnvironmentPostProcessor` et `Ordered` (exécuté après `ConfigDataEnvironmentPostProcessor`, avant l'initialisation des beans applicatifs).
    - Lit `myfamilybudget.deployment.mode` (qui résout aussi la variable d'environnement `MYFAMILYBUDGET_DEPLOYMENT_MODE` via le relaxed binding Spring Boot et via `${MYFAMILYBUDGET_DEPLOYMENT_MODE:}` dans `application.yml`).
    - Valide la valeur avec `DeploymentMode.parse(...)`.
    - Aucun défaut silencieux : si absent ou vide dans n'importe quel profil, le démarrage échoue immédiatement avec un message clair.
  - Dans `back/bootstrap/src/main/resources/application.yml` : ajouter `myfamilybudget.deployment.mode: ${MYFAMILYBUDGET_DEPLOYMENT_MODE:}` avec commentaire explicatif (et ne pas définir de défaut).
  - Dans `back/bootstrap/src/test/resources/application.yml` : définir `myfamilybudget.deployment.mode: SINGLE_USER` pour préserver les tests existants.
- **Critères d'acceptation & tests :**
  - `SINGLE_USER` accepté.
  - `MULTI_USER` accepté.
  - Absent / vide / blanc / inconnu (`"multi_user"`, `"DEV"`, etc.) lève `IllegalStateException` explicite.
  - Aucune valeur lue depuis la base de données.

### TS-01.2 — Compatibilité base de données / mode et garde-fou console H2 (US-01.3)
- **Statut :** ✅ Terminé
- **Commit prévu :** `feat(config): interdit MULTI_USER avec H2 hors test et désactive la console H2`
- **Fichiers à modifier :**
  - `back/bootstrap/src/main/java/com/moe/myfamilybudget/config/DeploymentModeEnvironmentPostProcessor.java`
  - `back/bootstrap/src/test/java/com/moe/myfamilybudget/config/DeploymentModeEnvironmentPostProcessorTest.java`
- **Spécification technique :**
  - Détecter H2 via `spring.datasource.url` (commence par `jdbc:h2:`, insensible à la casse) ou `spring.datasource.driver-class-name` égal à `org.h2.Driver`.
  - Si `mode == MULTI_USER` :
    - Forcer `spring.h2.console.enabled=false` en ajoutant une `MapPropertySource` nommée `mfbDeploymentGuards` en tête de `MutablePropertySources` (`addFirst`).
    - Si H2 est détecté et que les profils actifs ne contiennent pas `test`, lever `IllegalStateException` explicite indiquant que `MULTI_USER` requiert PostgreSQL (H2 ne supporte pas RLS).
  - Les couples `SINGLE_USER + H2`, `SINGLE_USER + PostgreSQL`, `MULTI_USER + PostgreSQL` et `MULTI_USER + H2 (profil test)` démarrent sans erreur.
- **Critères d'acceptation & tests :**
  - Tests unitaires pour les 5 cas : `SINGLE_USER+H2`, `SINGLE_USER+PG`, `MULTI_USER+PG`, `MULTI_USER+H2` (échec), `MULTI_USER+H2` avec profil `test` (autorisé + `spring.h2.console.enabled == false`).

### TS-01.3 — Diagnostic Actuator minimal (`health`, `info`) et log de démarrage (US-01.2)
- **Statut :** ✅ Terminé
- **Commit prévu :** `feat(config): expose le mode de déploiement via actuator info`
- **Fichiers à créer / modifier :**
  - `back/bootstrap/pom.xml`
  - `back/bootstrap/src/main/resources/application.yml`
  - `back/bootstrap/src/main/java/com/moe/myfamilybudget/config/DeploymentInfoContributor.java`
  - `back/bootstrap/src/main/java/com/moe/myfamilybudget/config/DeploymentProperties.java` (activation via `@EnableConfigurationProperties` ou `@Component`)
  - `back/bootstrap/src/test/java/com/moe/myfamilybudget/config/DeploymentInfoContributorTest.java`
- **Spécification technique :**
  - Ajouter la dépendance `org.springframework.boot:spring-boot-starter-actuator` dans `back/bootstrap/pom.xml`.
  - Dans `application.yml` :
    ```yaml
    management:
      endpoints:
        web:
          exposure:
            include: health,info
      endpoint:
        health:
          show-details: never
      info:
        env:
          enabled: false
    ```
  - Créer `DeploymentInfoContributor implements InfoContributor` qui :
    - Publie `builder.withDetail("deployment", Map.of("mode", properties.getMode().name()))`.
    - Logue au niveau `INFO` au démarrage (dans un `@EventListener(ApplicationReadyEvent.class)` ou constructeur de configuration) : `Mode de déploiement actif : {}`.
  - Aucun secret, mot de passe ou variable d'environnement brute n'est exposé.
- **Critères d'acceptation & tests :**
  - Test unitaire de `DeploymentInfoContributor` vérifiant que `info.getDetails().get("deployment")` contient `mode` et rien de sensible.

### TS-01.4 — Fichier `.env` portable (`SINGLE_USER`) et test automatique d'archive (US-01.4)
- **Statut :** ✅ Terminé
- **Commit prévu :** `feat(deploy): embarque un .env SINGLE_USER dans la distribution portable`
- **Fichiers à créer / modifier :**
  - `back/bootstrap/src/assembly/portable.env`
  - `back/bootstrap/src/assembly/portable-distribution.xml`
  - `back/bootstrap/src/test/java/com/moe/myfamilybudget/config/PortableDistributionEnvTest.java`
- **Spécification technique :**
  - Créer `back/bootstrap/src/assembly/portable.env` (versionné dans Git car non nommé `.env` et ne contenant aucun secret) :
    ```dotenv
    # Configuration par defaut de la distribution portable autonome MyFamilyBudget.
    # Aucun secret ne doit figurer dans ce fichier distribue.
    MYFAMILYBUDGET_DEPLOYMENT_MODE=SINGLE_USER
    ```
  - Dans `portable-distribution.xml`, ajouter une entrée `<file>` copiant `${project.basedir}/src/assembly/portable.env` vers `<outputDirectory>/</outputDirectory>` avec `<destName>.env</destName>` et `<filtered>false</filtered>`.
  - Ajouter `PortableDistributionEnvTest` vérifiant :
    1. Que `src/assembly/portable.env` existe, définit `MYFAMILYBUDGET_DEPLOYMENT_MODE=SINGLE_USER`, et ne contient aucune clé sensible (password/secret/key/token).
    2. Que `src/assembly/portable-distribution.xml` référence `portable.env` et le destination `.env`.
    3. Si l'archive `target/MyFamilyBudget-*.zip` est présente (après `mvn package`), ouvrir le ZIP et vérifier que `MyFamilyBudget/.env` est présent et contient `MYFAMILYBUDGET_DEPLOYMENT_MODE=SINGLE_USER`.
- **Critères d'acceptation & tests :**
  - `mvn test -pl bootstrap` valide les assertions source + descriptor.
  - `mvn package -pl bootstrap -am` produit le ZIP contenant `MyFamilyBudget/.env`, vérifié automatiquement par le test (ou script de vérification dans la foulée).

### TS-01.5 — Configuration Docker, `.env.example` et séparation secrets (US-01.4)
- **Statut :** ✅ Terminé
- **Commit prévu :** `chore(deploy): configure MYFAMILYBUDGET_DEPLOYMENT_MODE dans Docker et .env.example`
- **Fichiers à modifier :**
  - `.env.example`
  - `docker-compose.yml`
  - `docker-compose.prod.yml`
- **Spécification technique :**
  - Dans `.env.example`, section Application : ajouter `MYFAMILYBUDGET_DEPLOYMENT_MODE=SINGLE_USER` (commenté pour expliquer `SINGLE_USER` vs `MULTI_USER`, sans secret).
  - Dans `docker-compose.yml` et `docker-compose.prod.yml`, sous `services.app.environment` : ajouter
    `MYFAMILYBUDGET_DEPLOYMENT_MODE: ${MYFAMILYBUDGET_DEPLOYMENT_MODE:?MYFAMILYBUDGET_DEPLOYMENT_MODE doit etre defini (SINGLE_USER ou MULTI_USER)}`
    afin de rendre l'absence de variable immédiatement bloquante avant même le démarrage du conteneur.
  - Ne rien inscrire de sensible ni de mode figé dans `Dockerfile`.
- **Critères d'acceptation & tests :**
  - Relecture `git diff` confirmant l'absence de tout secret et la cohérence entre `.env.example`, `docker-compose.yml`, `docker-compose.prod.yml` et `Dockerfile`.

## 4. Journal d'avancement

| Date | Événement | Commit |
|---|---|---|
| 2026-12-29 | Création du document de suivi et découpage d'EPIC-01 en 4 User Stories (US-01.1 à US-01.4). | `40ee2259` |
| 2026-12-29 | Découpage des 4 User Stories en 5 Technical Stories détaillées (TS-01.1 à TS-01.5). | `01f4d5da` |
| 2026-12-29 | TS-01.1 terminée : `DeploymentMode`, `DeploymentProperties`, `DeploymentModeEnvironmentPostProcessor`, `spring.factories`, config YAML et tests unitaires (5/5 OK). | `e95c13a1` |
| 2026-12-29 | TS-01.2 terminée : garde-fou `MULTI_USER` + H2 hors profil `test` et désactivation forcée de la console H2 en `MULTI_USER` (10/10 tests OK). | `17319005` |
| 2026-12-29 | TS-01.3 terminée : `spring-boot-starter-actuator` (`health,info`), `DeploymentInfoContributor`, log de démarrage et test unitaire. | `e4f3be92` |
| 2026-12-29 | TS-01.4 terminée : `portable.env` (`SINGLE_USER`), intégration dans `portable-distribution.xml` et `PortableDistributionEnvTest`. | `7a429bec` |
| 2026-12-29 | TS-01.5 terminée : `MYFAMILYBUDGET_DEPLOYMENT_MODE` dans `.env.example`, `docker-compose.yml` et `docker-compose.prod.yml` (fail-fast `:?`). EPIC-01 clôturée (14/14 tests verts). | commit TS-01.5 |
