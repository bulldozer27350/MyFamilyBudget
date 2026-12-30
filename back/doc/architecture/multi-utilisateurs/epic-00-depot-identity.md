# EPIC-00 — Création et raccordement du dépôt `myfamilybudget-domain-identity`

**Statut global :** 🟡 En cours de cadrage (User Stories validées)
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
| **US-00.1** | En tant que développeur, je veux initialiser le dépôt `myfamilybudget-domain-identity` avec la structure Maven standard des silos (`domain-identity`, `identity-api`, `identity-core`, `${revision}`, `flatten-maven-plugin`, `japicmp-maven-plugin`, packages `com.moe.myfamilybudget.domain.identity.*`). | ⚪ À découper |
| **US-00.2** | En tant que mainteneur, je veux doter `myfamilybudget-domain-identity` des fichiers d'outillage et de gouvernance alignés sur les autres silos (`cliff.toml`, `CONTRIBUTING.md`, `README.md`, `CHANGELOG.md`, `release-note.md`, `.github/workflows/ci.yml`, `scripts/suggest-version-bump.py`). | ⚪ À découper |
| **US-00.3** | En tant que développeur, je veux raccorder `identity` à l'agrégateur local `D:\Depots\MyFamilyBudgetApplication\back\pom.xml` et déclarer `identity-api` / `identity-core` dans `MyFamilyBudget/back/myfamilybudget-bom/pom.xml`. | ⚪ À découper |

## 3. Journal d'avancement

| Date | Événement | Dépôt / Commit |
|---|---|---|
| 2026-12-30 | Création du document de suivi et découpage d'EPIC-00 en 3 User Stories (US-00.1 à US-00.3). | `MyFamilyBudget` *(à venir)* |
