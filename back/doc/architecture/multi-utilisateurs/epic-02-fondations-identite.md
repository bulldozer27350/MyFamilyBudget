# EPIC-02 — Fondations identité, comptes et Workspaces

**Statut global :** 🟡 En cours de cadrage (User Stories validées)
**Dépôt principal :** `myfamilybudget-domain-identity` (`D:\Depots\MyFamilyBudgetApplication\back\identity`, branche `multi_users`)
**Exigences couvertes :** `ID-001` à `ID-005`
**Scope Conventional Commits :** `identity`
**Documents de référence :**
- [36-backlog-multi-utilisateurs-mfb.md](../36-backlog-multi-utilisateurs-mfb.md) (v4)
- [37-decoupage-epics-multi-utilisateurs.md](../37-decoupage-epics-multi-utilisateurs.md) (v3)

## 1. Décisions actées pour EPIC-02 (30/12/2026)

| # | Sujet | Décision retenue |
|---|---|---|
| Q1 | Type d'identifiant technique | `UUID` pour `User`, `Workspace` et `UserWorkspace`. |
| Q2 | Préfixe des tables SQL | Préfixe `identity_` (`identity_user`, `identity_workspace`, `identity_user_workspace`), aligné sur D4 et évitant le mot réservé PostgreSQL `user`. |
| Q3 | Normalisation des adresses e-mail | Value object `EmailAddress` dans `identity-api` appliquant `strip().toLowerCase(Locale.ROOT)` + contrainte `UNIQUE` SQL standard (portable H2 / PostgreSQL). |
| Q4 | Emplacement des migrations Liquibase | `identity-core/src/main/resources/db/changelog/identity-core/identity-core.changelog.xml` (convention classpath identique aux autres silos). La ligne `<include>` dans `db.changelog-master.xml` de `MyFamilyBudget` sera ajoutée en même temps que la dépendance `identity-core` dans `bootstrap/pom.xml`. |
| Q5 | Dépendance dans `bootstrap/pom.xml` | Différée à EPIC-03 (lors de l'arrivée des premiers contrôleurs/services web consommés par `MyFamilyBudget`). En fin d'EPIC-02, `identity` est installé en `.m2` local via `mvn -o install`. |

## 2. User Stories

| ID | User Story | Exigences couvertes | Statut |
|---|---|---|---|
| **US-02.1** | En tant que système, je veux représenter un utilisateur (`User`) avec un identifiant `UUID`, une adresse e-mail unique normalisée (`EmailAddress`), un état de validation de l'e-mail, un hash de mot de passe (nullable avant définition), des dates de création / dernière authentification réussie, et un port de persistance dans `identity-api`. | `ID-001` | ⚪ À découper |
| **US-02.2** | En tant que système, je veux représenter un `Workspace` avec un identifiant `UUID`, un libellé optionnel, un état de cycle de vie (`ACTIVE`, `PENDING_DELETION`) et des timestamps de création / mise à jour. | `ID-002` | ⚪ À découper |
| **US-02.3** | En tant que système, je veux porter l'association `UserWorkspace` (`id`, `user_id`, `workspace_id`, `session_id` nullable, `enabled`, `created_at`, `updated_at`) garantissant l'unicité `(user_id, workspace_id)`, l'unicité de `user_id` (« un compte, un Workspace ») et l'unicité partielle de `workspace_id` lorsque `session_id IS NOT NULL`. | `ID-003`, `ID-005` | ⚪ À découper |
| **US-02.4** | En tant que nouvel utilisateur, je veux que la création de mon compte et de son Workspace initial (avec l'association `UserWorkspace`) soit atomique, refuse toute adresse e-mail déjà connue et empêche tout rattachement d'un compte existant à un second Workspace. | `ID-004`, `ID-005` | ⚪ À découper |
| **US-02.5** | En tant qu'exploitant / intégrateur, je veux disposer des migrations Liquibase du silo `identity` (compatibles PostgreSQL et H2 pour les tests) ainsi que d'une suite de tests validant les règles métier et les contraintes de persistance. | `ID-001` à `ID-005` | ⚪ À découper |

## 3. Journal d'avancement

| Date | Événement | Dépôt / Commit |
|---|---|---|
| 2026-12-30 | Création du document de suivi et découpage d'EPIC-02 en 5 User Stories (US-02.1 à US-02.5). | `MyFamilyBudget` *(à venir)* |
