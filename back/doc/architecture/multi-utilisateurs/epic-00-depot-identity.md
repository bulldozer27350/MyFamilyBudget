# EPIC-00 — Création et raccordement du dépôt `myfamilybudget-domain-identity`

**Statut global :** ✅ Terminée (TS-00.1 à TS-00.4 implémentées)
**Dépôts cibles :**
- `myfamilybudget-domain-identity` (`D:\Depots\MyFamilyBudgetApplication\back\identity`)
- `domains/pom.xml` agrégateur (`D:\Depots\MyFamilyBudgetApplication\back\pom.xml`, hors dépôt Git)
- `MyFamilyBudget` (`back/myfamilybudget-bom/pom.xml`, branche `multi_users`)

**Exigences couvertes :** principes de la section 2 du backlog `36` (décision 12), prérequis à `ID-*`, `AUTH-*`, `SESS-*`, `INV-*`, `DEL-*`
**Scope Conventional Commits :** `identity`
**Documents de référence :**
- [36-backlog-multi-utilisateurs-mfb.md](../36-backlog-multi-utilisateurs-mfb.md) (v4)
- [37-decoupage-epics-multi-utilisateurs.md](../37-decoupage-epics-multi-utilisateurs.md) (v3)

## 1. Décisions actées pour EPIC-00 (30/12/2026)

| # | Sujet | Décision retenue |
|---|---|---|
| Q1 | Branches Git dans `identity` | Un commit initial propre sur `main` (squelette Maven minimal), puis création de la branche `multi_users` pour les évolutions suivantes (symétrie avec `MyFamilyBudget`). |
| Q2 | Version du BOM dans `identity/pom.xml` | `0.3.1-SNAPSHOT` (alignée sur le BOM réel de `MyFamilyBudget` dans la branche `multi_users`, plutôt que `1.0.0-SNAPSHOT` resté dans `settings`). |
| Q3 | Déclaration dans `bootstrap/pom.xml` | Ajout de `identity.version` (`0.0.1-SNAPSHOT`) et des entrées `identity-api` / `identity-core` dans `myfamilybudget-bom/pom.xml` dès EPIC-00 ; ajout dans `bootstrap/pom.xml` différé à EPIC-02 pour ne pas casser le build isolé de `MyFamilyBudget` tant que le silo est vide. |
| Q4 | Documentation `irs.adoc` / `srs.adoc` | `README.md` clair dès EPIC-00 ; `irs.adoc` / `srs.adoc` reportés à EPIC-02 quand les premiers contrats existeront (aligné sur le gabarit réel de `settings`). |

## 2. User Stories

| ID | User Story | Statut |
|---|---|---|
| **US-00.1** | En tant que développeur, je veux initialiser le dépôt `myfamilybudget-domain-identity` avec la structure Maven standard des silos (`domain-identity`, `identity-api`, `identity-core`, `${revision}`, `flatten-maven-plugin`, `japicmp-maven-plugin`, packages `com.moe.myfamilybudget.domain.identity.*`). | ✅ Terminée (TS-00.1) |
| **US-00.2** | En tant que mainteneur, je veux doter `myfamilybudget-domain-identity` des fichiers d'outillage et de gouvernance alignés sur les autres silos (`cliff.toml`, `CONTRIBUTING.md`, `README.md`, `CHANGELOG.md`, `release-note.md`, `.github/workflows/ci.yml`, `scripts/suggest-version-bump.py`). | ✅ Terminée (TS-00.2) |
| **US-00.3** | En tant que développeur, je veux raccorder `identity` à l'agrégateur local `D:\Depots\MyFamilyBudgetApplication\back\pom.xml` et déclarer `identity-api` / `identity-core` dans `MyFamilyBudget/back/myfamilybudget-bom/pom.xml`. | ✅ Terminée (TS-00.3, TS-00.4) |

## 3. Technical Stories

### TS-00.1 — Squelette Maven multi-modules dans `myfamilybudget-domain-identity` (US-00.1)
- **Statut :** ✅ Terminé
- **Dépôt / branche :** `myfamilybudget-domain-identity` (commit initial sur `main`, puis création de `multi_users`)
- **Commit prévu :** `chore(identity): initialise la structure Maven du silo`
- **Fichiers à créer :**
  - `.gitignore`
  - `pom.xml` (`artifactId`: `domain-identity`, `revision`: `0.0.1-SNAPSHOT`, `myfamilybudget-bom.version`: `0.3.1-SNAPSHOT`, `flatten-maven-plugin` `1.6.0`, `japicmp-maven-plugin` `0.23.1`, dépôts GitHub Packages `mfb-packages` + `github`)
  - `identity-api/pom.xml` (contrats purs JDK, sans Spring ni JPA, `japicmp` avec `ignoreMissingOldVersion=true`)
  - `identity-core/pom.xml` (implémentation, dépend de `identity-api` et `infra-jpa`, `japicmp` avec `ignoreMissingOldVersion=true`)
  - `identity-api/src/main/java/com/moe/myfamilybudget/domain/identity/api/package-info.java`
  - `identity-core/src/main/java/com/moe/myfamilybudget/domain/identity/core/package-info.java`
- **Critères d'acceptation :**
  - Build Maven `mvn -o clean compile` réussi dans `identity` (sans dépendance vers un autre silo métier).
  - Commit initial propre sur `main`, puis checkout de la branche `multi_users`.

### TS-00.2 — Outillage, CI et gouvernance du dépôt `myfamilybudget-domain-identity` (US-00.2)
- **Statut :** ✅ Terminé
- **Dépôt / branche :** `myfamilybudget-domain-identity` (`multi_users`)
- **Commit prévu :** `chore(identity): ajoute la CI, cliff.toml et la documentation de base`
- **Fichiers à créer (adaptés du gabarit `settings`) :**
  - `cliff.toml`
  - `CONTRIBUTING.md`
  - `README.md`
  - `CHANGELOG.md`
  - `release-note.md`
  - `.github/workflows/ci.yml`
  - `scripts/suggest-version-bump.py`
- **Critères d'acceptation :**
  - Aucune référence résiduelle à `settings` / `Paramètres` dans les fichiers créés.

### TS-00.3 — Déclaration de `identity` dans l'agrégateur local `domains/pom.xml` (US-00.3)
- **Statut :** ✅ Terminé
- **Emplacement :** `D:\Depots\MyFamilyBudgetApplication\back\pom.xml` (hors dépôt Git — pas de commit)
- **Modification :** ajout de `<module>identity</module>` dans `<modules>` (ordre alphabétique entre `goals` et `market`).

### TS-00.4 — Déclaration de `identity-api` et `identity-core` dans `myfamilybudget-bom` (US-00.3)
- **Statut :** ✅ Terminé
- **Dépôt / branche :** `MyFamilyBudget` (`multi_users`)
- **Commit prévu :** `build(bom): déclare identity-api et identity-core en 0.0.1-SNAPSHOT`
- **Fichier à modifier :** `back/myfamilybudget-bom/pom.xml`
  - Propriété `<identity.version>0.0.1-SNAPSHOT</identity.version>` (sur le modèle de `<credit.version>`).
  - Entrées `<dependency>` pour `identity-api` et `identity-core` dans `<dependencyManagement>`.
  - `back/bootstrap/pom.xml` volontairement inchangé jusqu'à EPIC-02 (Q3 Option A).

## 4. Journal d'avancement

| Date | Événement | Dépôt / Commit |
|---|---|---|
| 2026-12-30 | Création du document de suivi et découpage d'EPIC-00 en 3 User Stories (US-00.1 à US-00.3). | `MyFamilyBudget` / `78e6389d` |
| 2026-12-30 | Découpage des 3 User Stories en 4 Technical Stories (TS-00.1 à TS-00.4). | `MyFamilyBudget` / `9cbc03c2` |
| 2026-12-30 | TS-00.1 terminée : squelette Maven `domain-identity`, `identity-api`, `identity-core` sur `main`, puis création de `multi_users`. | `identity` / `684ac36` |
| 2026-12-30 | TS-00.2 terminée : CI GitHub Actions, `cliff.toml`, `CONTRIBUTING.md`, `README.md`, `CHANGELOG.md`, `release-note.md`, `suggest-version-bump.py`. | `identity` / `6b70b4a` |
| 2026-12-30 | TS-00.3 terminée : `<module>identity</module>` ajouté à `D:\Depots\MyFamilyBudgetApplication\back\pom.xml`. | hors dépôt Git |
| 2026-12-30 | TS-00.4 terminée : `identity.version` (`0.0.1-SNAPSHOT`), `identity-api` et `identity-core` déclarés dans `myfamilybudget-bom/pom.xml`. | `MyFamilyBudget` / commit TS-00.4 |
