# EPIC-02 — Fondations identité, comptes et Workspaces

**Statut global :** ✅ Terminée (TS-02.1 à TS-02.5 implémentées, 7/7 tests verts, installé en `.m2` local)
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
| **US-02.1** | En tant que système, je veux représenter un utilisateur (`User`) avec un identifiant `UUID`, une adresse e-mail unique normalisée (`EmailAddress`), un état de validation de l'e-mail, un hash de mot de passe (nullable avant définition), des dates de création / dernière authentification réussie, et un port de persistance dans `identity-api`. | `ID-001` | ✅ Terminée (TS-02.1, TS-02.2) |
| **US-02.2** | En tant que système, je veux représenter un `Workspace` avec un identifiant `UUID`, un libellé optionnel, un état de cycle de vie (`ACTIVE`, `PENDING_DELETION`) et des timestamps de création / mise à jour. | `ID-002` | ✅ Terminée (TS-02.1, TS-02.2) |
| **US-02.3** | En tant que système, je veux porter l'association `UserWorkspace` (`id`, `user_id`, `workspace_id`, `session_id` nullable, `enabled`, `created_at`, `updated_at`) garantissant l'unicité `(user_id, workspace_id)`, l'unicité de `user_id` (« un compte, un Workspace ») et l'unicité partielle de `workspace_id` lorsque `session_id IS NOT NULL`. | `ID-003`, `ID-005` | ✅ Terminée (TS-02.1, TS-02.2, TS-02.4) |
| **US-02.4** | En tant que nouvel utilisateur, je veux que la création de mon compte et de son Workspace initial (avec l'association `UserWorkspace`) soit atomique, refuse toute adresse e-mail déjà connue et empêche tout rattachement d'un compte existant à un second Workspace. | `ID-004`, `ID-005` | ✅ Terminée (TS-02.3) |
| **US-02.5** | En tant qu'exploitant / intégrateur, je veux disposer des migrations Liquibase du silo `identity` (compatibles PostgreSQL et H2 pour les tests) ainsi que d'une suite de tests validant les règles métier et les contraintes de persistance. | `ID-001` à `ID-005` | ✅ Terminée (TS-02.4, TS-02.5) |

## 3. Technical Stories

### TS-02.1 — Contrats et modèles purs dans `identity-api` (US-02.1, US-02.2, US-02.3)
- **Statut :** ✅ Terminé
- **Dépôt / branche :** `myfamilybudget-domain-identity` (`multi_users`)
- **Commit prévu :** `feat(identity): ajoute les modèles et ports du domaine dans identity-api`
- **Packages & classes (`com.moe.myfamilybudget.domain.identity.api`) :**
  - `EmailAddress` : record validant format minimal (non nul, contient un `@` entouré de texte, sans espace) et normalisant systématiquement en `strip().toLowerCase(Locale.ROOT)`.
  - `WorkspaceStatus` : enum `ACTIVE`, `PENDING_DELETION`.
  - `IdentityUser` : record (`UUID id`, `EmailAddress email`, `boolean emailVerified`, `String passwordHash` nullable, `Instant createdAt`, `Instant lastAuthenticatedAt` nullable).
  - `Workspace` : record (`UUID id`, `String name` nullable, `WorkspaceStatus status`, `Instant createdAt`, `Instant updatedAt`).
  - `UserWorkspace` : record (`UUID id`, `UUID userId`, `UUID workspaceId`, `UUID sessionId` nullable, `boolean enabled`, `Instant createdAt`, `Instant updatedAt`).
  - Ports de lecture/écriture purs (sans Spring ni JPA) :
    - `IdentityUserRepositoryPort` (`save`, `findById`, `findByEmail`, `existsByEmail`)
    - `WorkspaceRepositoryPort` (`save`, `findById`)
    - `UserWorkspaceRepositoryPort` (`save`, `findByUserId`, `findByUserIdAndWorkspaceId`, `findActiveSessionByWorkspaceId`, `existsByUserId`)
  - Exceptions métier :
    - `EmailAlreadyInUseException`
    - `UserAlreadyAssignedToWorkspaceException`
  - Contrat applicatif : `IdentityRegistrationService` (`registerWithNewWorkspace(EmailAddress email, String passwordHash, String workspaceName)` retournant `RegistrationResult(IdentityUser user, Workspace workspace, UserWorkspace membership)`).
- **Contraintes :** aucune dépendance externe en production (JDK 21 uniquement).

### TS-02.2 — Entités JPA, repositories Spring Data, mappers et adaptateurs dans `identity-core` (US-02.1, US-02.2, US-02.3)
- **Statut :** ✅ Terminé
- **Dépôt / branche :** `myfamilybudget-domain-identity` (`multi_users`)
- **Commit prévu :** `feat(identity): ajoute la persistance JPA dans identity-core`
- **Packages & classes (`com.moe.myfamilybudget.domain.identity.core.persistence`) :**
  - `IdentityUserEntity` (`@Table(name = "identity_user")`, `@Id UUID id`, `email` unique non null, `email_verified`, `password_hash` nullable, `created_at`, `last_authenticated_at` nullable).
  - `WorkspaceEntity` (`@Table(name = "identity_workspace")`, `@Id UUID id`, `name` nullable, `status` `@Enumerated(EnumType.STRING)`, `created_at`, `updated_at`).
  - `UserWorkspaceEntity` (`@Table(name = "identity_user_workspace")` avec contraintes uniques `(user_id, workspace_id)` et `user_id`, `@Id UUID id`, `user_id`, `workspace_id`, `session_id` nullable, `enabled`, `created_at`, `updated_at`).
  - Repositories Spring Data JPA :
    - `SpringDataIdentityUserRepository`
    - `SpringDataWorkspaceRepository`
    - `SpringDataUserWorkspaceRepository`
  - Mapper pur `IdentityPersistenceMapper` (conversions bidirectionnelles entité ↔ record API).
  - Adaptateurs `@Repository` implémentant les ports de `identity-api` :
    - `JpaIdentityUserStore`
    - `JpaWorkspaceStore`
    - `JpaUserWorkspaceStore`

### TS-02.3 — Service transactionnel d'inscription initiale et garde-fou « un compte, un Workspace » (US-02.4)
- **Statut :** ✅ Terminé
- **Dépôt / branche :** `myfamilybudget-domain-identity` (`multi_users`)
- **Commit prévu :** `feat(identity): implémente la création atomique compte + Workspace`
- **Classes (`com.moe.myfamilybudget.domain.identity.core.service`) :**
  - `DefaultIdentityRegistrationService` (`@Service`, `@Transactional`) :
    - Vérifie `userRepository.existsByEmail(email)` → lève `EmailAlreadyInUseException` si déjà présent.
    - Crée `IdentityUser` (`emailVerified = false`, `createdAt = clock.instant()`), `Workspace` (`status = ACTIVE`), et `UserWorkspace` (`sessionId = null`, `enabled = true`).
    - Sauvegarde les 3 agrégats dans la même transaction.
    - Expose également une méthode utilitaire `assignUserToWorkspace(UUID userId, UUID workspaceId)` vérifiant `userWorkspaceRepository.existsByUserId(userId)` → lève `UserAlreadyAssignedToWorkspaceException` (« un compte, un Workspace »).
  - Constructeur acceptant un `Clock` (par défaut `Clock.systemUTC()` via bean ou constructeur secondaire) pour des tests déterministes.

### TS-02.4 — Changelog Liquibase du silo `identity` (US-02.3, US-02.5)
- **Statut :** ✅ Terminé
- **Dépôt / branche :** `myfamilybudget-domain-identity` (`multi_users`)
- **Commit prévu :** `feat(identity): ajoute le changelog Liquibase initial`
- **Fichier :** `identity-core/src/main/resources/db/changelog/identity-core/identity-core.changelog.xml`
- **Contenu :**
  - Table `identity_user` (PK `id UUID`, `email VARCHAR(320) NOT NULL UNIQUE`, `email_verified BOOLEAN NOT NULL`, `password_hash VARCHAR(255)`, `created_at TIMESTAMP WITH TIME ZONE NOT NULL`, `last_authenticated_at TIMESTAMP WITH TIME ZONE`).
  - Table `identity_workspace` (PK `id UUID`, `name VARCHAR(255)`, `status VARCHAR(32) NOT NULL`, `created_at TIMESTAMP WITH TIME ZONE NOT NULL`, `updated_at TIMESTAMP WITH TIME ZONE NOT NULL`).
  - Table `identity_user_workspace` (PK `id UUID`, `user_id UUID NOT NULL`, `workspace_id UUID NOT NULL`, `session_id UUID`, `enabled BOOLEAN NOT NULL`, `created_at TIMESTAMP WITH TIME ZONE NOT NULL`, `updated_at TIMESTAMP WITH TIME ZONE NOT NULL`, FK internes vers `identity_user` et `identity_workspace`, contraintes `UNIQUE(user_id, workspace_id)` et `UNIQUE(user_id)`).
  - Index partiel unique `CREATE UNIQUE INDEX uq_identity_user_workspace_active_session ON identity_user_workspace (workspace_id) WHERE session_id IS NOT NULL` avec attribut `dbms="postgresql"` (SQL portable H2 documenté).

### TS-02.5 — Tests unitaires et installation locale Maven (US-02.5)
- **Statut :** ✅ Terminé
- **Dépôt / branche :** `myfamilybudget-domain-identity` (`multi_users`)
- **Commit prévu :** `test(identity): couvre EmailAddress et le service d'inscription`
- **Tests (JUnit 5) :**
  - `EmailAddressTest` (`identity-api`) : normalisation casse/espaces, rejet `null`/vide/sans `@`/avec espaces/domaine vide.
  - `DefaultIdentityRegistrationServiceTest` (`identity-core`) : inscription atomique réussie (`emailVerified = false`, `status = ACTIVE`, `sessionId = null`), rejet e-mail déjà connu (aucun Workspace créé), rejet rattachement d'un utilisateur déjà affecté à un Workspace.
- **Vérification :** `mvn -o clean install` dans `myfamilybudget-domain-identity` pour valider compilation + tests + installation locale `.m2`.

## 4. Journal d'avancement

| Date | Événement | Dépôt / Commit |
|---|---|---|
| 2026-12-30 | Création du document de suivi et découpage d'EPIC-02 en 5 User Stories (US-02.1 à US-02.5). | `MyFamilyBudget` / `a8f14b27` |
| 2026-12-30 | Découpage des 5 User Stories en 5 Technical Stories (TS-02.1 à TS-02.5). | `MyFamilyBudget` / `9b3cb699` |
| 2026-12-30 | TS-02.1 terminée : modèles, ports, exceptions et contrat de service dans `identity-api`. | `identity` / `bb8dc34` |
| 2026-12-30 | TS-02.2 terminée : entités JPA, repositories Spring Data, mappers et adaptateurs dans `identity-core`. | `identity` / `3e6997f` |
| 2026-12-30 | TS-02.3 terminée : `DefaultIdentityRegistrationService` transactionnel (création atomique compte + Workspace + garde-fou « un compte, un Workspace »). | `identity` / `3df2299` |
| 2026-12-30 | TS-02.4 terminée : changelog Liquibase initial (`identity_user`, `identity_workspace`, `identity_user_workspace`, index partiel PostgreSQL). | `identity` / `76c1b52` |
| 2026-12-30 | TS-02.5 terminée : `EmailAddressTest` (4/4), `DefaultIdentityRegistrationServiceTest` (3/3), `mvn -o clean install` réussi dans `identity`. EPIC-02 clôturée. | `identity` / `4e4fcdd` |
