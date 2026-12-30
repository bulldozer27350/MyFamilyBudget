# EPIC-04 — Sessions exclusives par Workspace

**Statut global :** ✅ Terminée (TS-04.1 à TS-04.4 implémentées, 21/21 tests verts dans `identity`)
**Dépôt principal :** `myfamilybudget-domain-identity` (`D:\Depots\MyFamilyBudgetApplication\back\identity`, branche `multi_users`)
**Exigences couvertes :** `SESS-001`, `SESS-002`
**Scope Conventional Commits :** `identity`
**Documents de référence :**
- [36-backlog-multi-utilisateurs-mfb.md](../36-backlog-multi-utilisateurs-mfb.md) (v4)
- [37-decoupage-epics-multi-utilisateurs.md](../37-decoupage-epics-multi-utilisateurs.md) (v3)

## 1. Décisions actées pour EPIC-04 (30/12/2026)

| # | Sujet | Décision retenue |
|---|---|---|
| Q1 | Conflit de session active | Exception dédiée `WorkspaceAlreadyLockedException` exposant les métadonnées non sensibles (identifiant de session détentrice, horodatage de dernière activité), sans jeton ni donnée sensible. |
| Q2 | Libération de session expirée | Libération paresseuse lors de l'acquisition (si la session référencée par `session_id` est expirée ou révoquée, elle est nettoyée sans exiger `forceReplace`) + méthode `releaseExpiredSession(workspaceId)` appelable par un scheduler. |
| Q3 | Notification de l'ancien détenteur | Événement tracé dans l'audit de sécurité + retour de `previousUserId` / `previousSessionId` dans `WorkspaceSessionClaim` pour découpler `identity` d'`infra-mail` (principe D1). |

## 2. User Stories

| ID | User Story | Exigences couvertes | Statut |
|---|---|---|---|
| **US-04.1** | En tant que membre d'un Workspace, je veux pouvoir acquérir la session exclusive de mon Workspace si aucune session active valide ne l'occupe, ou recevoir un refus explicite contenant les métadonnées non sensibles de la session détentrice. | `SESS-001` | ✅ Terminée (TS-04.1, TS-04.3) |
| **US-04.2** | En tant que membre d'un Workspace, je veux pouvoir reprendre le contrôle du Workspace avec confirmation explicite (`forceReplace = true`), ce qui révoque l'ancienne session, trace l'événement et retourne l'ancien détenteur afin de pouvoir l'informer. | `SESS-001` | ✅ Terminée (TS-04.1, TS-04.3) |
| **US-04.3** | En tant que système, je veux libérer automatiquement le Workspace lorsqu'une session active est révoquée, déconnectée ou expirée (inactivité ou expiration absolue). | `SESS-001` | ✅ Terminée (TS-04.3) |
| **US-04.4** | En tant que système, je veux garantir le verrouillage optimiste (`@Version`) sur `UserWorkspaceEntity` et `WorkspaceEntity` afin d'éviter toute corruption concurrente. | `SESS-002` | ✅ Terminée (TS-04.2) |

## 3. Technical Stories

### TS-04.1 — Contrats API pour les sessions exclusives par Workspace (US-04.1, US-04.2)
- **Statut :** ✅ Terminé
- **Dépôt / branche :** `myfamilybudget-domain-identity` (`multi_users`)
- **Commit prévu :** `feat(identity): ajoute les contrats de session exclusive par Workspace`
- **Fichiers à créer / modifier (`identity-api`) :**
  - `com.moe.myfamilybudget.domain.identity.api.auth.UserSessionRepositoryPort` : ajout de `Optional<UserSession> findById(UUID id)`.
  - `com.moe.myfamilybudget.domain.identity.api.auth.SecurityEventType` : ajout de `WORKSPACE_SESSION_CLAIMED`, `WORKSPACE_SESSION_REPLACED`, `WORKSPACE_SESSION_RELEASED`.
  - `com.moe.myfamilybudget.domain.identity.api.auth.WorkspaceAlreadyLockedException` : exception exposant `workspaceId`, `holderSessionId` et `holderLastActivityAt` (aucun jeton ni secret).
  - `com.moe.myfamilybudget.domain.identity.api.auth.WorkspaceSessionService` :
    - `WorkspaceSessionClaim claimWorkspaceSession(UUID userId, UUID workspaceId, UUID sessionId, boolean forceReplace)`
    - `void releaseSession(UUID userId, UUID workspaceId, UUID sessionId)`
    - `boolean releaseExpiredSession(UUID workspaceId)`
    - record `WorkspaceSessionClaim(UUID workspaceId, UUID sessionId, boolean replacedPrevious, UUID previousUserId, UUID previousSessionId)`.

### TS-04.2 — Verrouillage optimiste `@Version` et migration Liquibase (US-04.4)
- **Statut :** ✅ Terminé
- **Dépôt / branche :** `myfamilybudget-domain-identity` (`multi_users`)
- **Commit prévu :** `feat(identity): ajoute le verrouillage optimiste sur Workspace et UserWorkspace`
- **Fichiers à modifier (`identity-core`) :**
  - `WorkspaceEntity` : ajout `@Version @Column(name = "version", nullable = false) private long version;`.
  - `UserWorkspaceEntity` : ajout `@Version @Column(name = "version", nullable = false) private long version;`.
  - `identity-core.changelog.xml` : ajout du `changeSet` `identity-core-4-optimistic-locking` ajoutant la colonne `version BIGINT NOT NULL DEFAULT 0` sur `identity_workspace` et `identity_user_workspace`.

### TS-04.3 — Implémentation `DefaultWorkspaceSessionService` (US-04.1, US-04.2, US-04.3)
- **Statut :** ✅ Terminé
- **Dépôt / branche :** `myfamilybudget-domain-identity` (`multi_users`)
- **Commit prévu :** `feat(identity): implémente l'exclusivité de session par Workspace`
- **Fichier à créer (`identity-core`) :** `com.moe.myfamilybudget.domain.identity.core.auth.DefaultWorkspaceSessionService` (`@Transactional` sur les méthodes d'écriture) :
  - Vérifie l'appartenance active (`enabled`) de `userId` à `workspaceId`.
  - Vérifie l'existence et la validité (non révoquée, non expirée en inactivité ou absolue) de la `UserSession` demandée.
  - Si un autre membre (ou une autre session) occupe `session_id` sur le Workspace :
    - Si l'ancienne session est absente, révoquée ou expirée : nettoyage paresseux sans demander `forceReplace`.
    - Si l'ancienne session est encore active et `!forceReplace` : lève `WorkspaceAlreadyLockedException` avec `workspaceId`, `holderSessionId`, `holderLastActivityAt`.
    - Si l'ancienne session est encore active et `forceReplace == true` : libère l'ancien `UserWorkspace`, révoque l'ancienne `UserSession`, trace `WORKSPACE_SESSION_REPLACED` et retourne `previousUserId` / `previousSessionId`.
  - Enregistre `sessionId` sur le `UserWorkspace` du demandeur et trace `WORKSPACE_SESSION_CLAIMED`.
  - `releaseSession` libère `session_id` s'il correspond et trace `WORKSPACE_SESSION_RELEASED`.
  - `releaseExpiredSession` vérifie si la session détentrice est expirée/révoquée et la nettoie.

### TS-04.4 — Tests unitaires et installation locale Maven (US-04.1 à US-04.4)
- **Statut :** ✅ Terminé
- **Dépôt / branche :** `myfamilybudget-domain-identity` (`multi_users`)
- **Commit prévu :** `test(identity): couvre les sessions exclusives par Workspace`
- **Tests (`DefaultWorkspaceSessionServiceTest`) :**
  - Acquisition libre réussie + audit `WORKSPACE_SESSION_CLAIMED`.
  - Conflit avec session active sans confirmation → `WorkspaceAlreadyLockedException` (métadonnées vérifiées).
  - Reprise avec `forceReplace = true` → ancienne session révoquée, ancien `UserWorkspace` libéré, nouveau lié, `previousUserId`/`previousSessionId` retournés, audit `WORKSPACE_SESSION_REPLACED`.
  - Libération paresseuse d'une session expirée (inactivité > 30 min) sans `forceReplace`.
  - `releaseSession` et `releaseExpiredSession`.
- **Vérification :** `mvn -o clean install` dans `myfamilybudget-domain-identity`.

## 4. Journal d'avancement

| Date | Événement | Dépôt / Commit |
|---|---|---|
| 2026-12-30 | Création du document de suivi et découpage d'EPIC-04 en 4 User Stories (US-04.1 à US-04.4). | `MyFamilyBudget` / `d2f2ceb2` |
| 2026-12-30 | Découpage des 4 User Stories en 4 Technical Stories (TS-04.1 à TS-04.4). | `MyFamilyBudget` / `3a18c5ef` |
| 2026-12-30 | TS-04.1 terminée : `WorkspaceSessionService`, `WorkspaceAlreadyLockedException`, événements d'audit et `findById` sur `UserSessionRepositoryPort`. | `identity` / `c392b7b` |
| 2026-12-30 | TS-04.2 terminée : `@Version` sur `WorkspaceEntity` et `UserWorkspaceEntity` + `changeSet` Liquibase `identity-core-4-optimistic-locking`. | `identity` / `b3119ab` |
| 2026-12-30 | TS-04.3 terminée : `DefaultWorkspaceSessionService` (libération paresseuse, conflit explicite, reprise confirmée, audit). | `identity` / `4c74e2b` |
| 2026-12-30 | TS-04.4 terminée : `DefaultWorkspaceSessionServiceTest` (4/4), total `identity` 21/21 tests verts (`mvn -o clean install` OK). EPIC-04 clôturée. | `identity` / commit TS-04.4 |
