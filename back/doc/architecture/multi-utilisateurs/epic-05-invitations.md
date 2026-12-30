# EPIC-05 — Invitations

**Statut global :** ✅ Terminée (TS-05.1 à TS-05.4 implémentées, 24/24 tests verts dans `identity`)
**Dépôt principal :** `myfamilybudget-domain-identity` (`D:\Depots\MyFamilyBudgetApplication\back\identity`, branche `multi_users`)
**Exigences couvertes :** `INV-001` à `INV-003`
**Scope Conventional Commits :** `identity`
**Documents de référence :**
- [36-backlog-multi-utilisateurs-mfb.md](../36-backlog-multi-utilisateurs-mfb.md) (v4)
- [37-decoupage-epics-multi-utilisateurs.md](../37-decoupage-epics-multi-utilisateurs.md) (v3)

## 1. Décisions actées pour EPIC-05 (30/12/2026)

| # | Sujet | Décision retenue |
|---|---|---|
| Q1 | Quota journalier | **2 invitations max par Workspace sur une fenêtre glissante de 24 h** (`createdAt >= now - 24h`), configurable via `InvitationPolicy`. |
| Q2 | Invitation `PENDING` existante | Révocation automatique de l'ancienne invitation `PENDING` du même couple `(workspaceId, email)` avant création de la nouvelle (compte dans le quota). |
| Q3 | Envoi e-mail d'invitation | `createInvitation` retourne `CreatedInvitation(invitation, rawToken)` sans dépendre d'`infra-mail` (principe D1) ; le raccordement vers `EmailOutboxPort` est tracé en section 5. |

## 2. User Stories

| ID | User Story | Exigences couvertes | Statut |
|---|---|---|---|
| **US-05.1** | En tant que membre d'un Workspace, je veux inviter une adresse e-mail inconnue de MFB (jeton unique hashé SHA-256 valable 7 jours), avec quota de 2 invitations par Workspace sur 24 h glissantes et révocation automatique d'un éventuel doublon `PENDING`. | `INV-001` | ✅ Terminée (TS-05.1, TS-05.3) |
| **US-05.2** | En tant qu'invité, je veux accepter une invitation valide uniquement avec l'adresse e-mail exacte visée, créant mon compte et me rattachant atomiquement au Workspace de l'invitation ; toute invitation expirée, révoquée, acceptée ou d'une autre adresse est refusée. | `INV-002` | ✅ Terminée (TS-05.1, TS-05.3) |
| **US-05.3** | En tant que membre d'un Workspace, je veux lister les invitations et leur état (`PENDING`, `ACCEPTED`, `EXPIRED`, `REVOKED`), révoquer une invitation en attente et tracer création, révocation et acceptation dans l'audit de sécurité. | `INV-003` | ✅ Terminée (TS-05.2, TS-05.3) |

## 3. Technical Stories

### TS-05.1 — Contrats, modèles et exceptions d'invitation dans `identity-api` (US-05.1, US-05.2)
- **Statut :** ✅ Terminé
- **Dépôt / branche :** `myfamilybudget-domain-identity` (`multi_users`)
- **Commit prévu :** `feat(identity): ajoute les contrats d'invitations dans identity-api`
- **Package `com.moe.myfamilybudget.domain.identity.api.invitation` :**
  - `InvitationStatus` : `PENDING`, `ACCEPTED`, `EXPIRED`, `REVOKED`.
  - `InvitationPolicy` : record (`Duration ttl = 7 jours`, `int maxPerWindow = 2`, `Duration rateWindow = 24 h`).
  - `WorkspaceInvitation` : record (`id`, `workspaceId`, `invitedByUserId`, `email`, `tokenHash`, `status`, `expiresAt`, `acceptedAt`, `revokedAt`, `createdAt`).
  - `WorkspaceInvitationRepositoryPort` : `save`, `findById`, `findByTokenHash`, `findByWorkspaceId`, `findPendingByWorkspaceIdAndEmail`, `countByWorkspaceIdAndCreatedAtAfter`.
  - `WorkspaceInvitationService` : `createInvitation`, `acceptInvitation`, `revokeInvitation`, `listInvitations`.
  - Exceptions : `InvitationLimitExceededException`, `InvalidInvitationException`, `InvitationEmailMismatchException`.
  - Ajout dans `SecurityEventType` : `INVITATION_CREATED`, `INVITATION_ACCEPTED`, `INVITATION_REVOKED`.

### TS-05.2 — Entité JPA `WorkspaceInvitationEntity`, adaptateur et Liquibase (US-05.3)
- **Statut :** ✅ Terminé
- **Dépôt / branche :** `myfamilybudget-domain-identity` (`multi_users`)
- **Commit prévu :** `feat(identity): ajoute la persistance JPA et Liquibase pour les invitations`
- **Fichiers (`identity-core`) :**
  - `WorkspaceInvitationEntity` (`@Table(name = "identity_workspace_invitation")`).
  - `SpringDataWorkspaceInvitationRepository`.
  - `JpaWorkspaceInvitationStore` implémentant `WorkspaceInvitationRepositoryPort`.
  - `changeSet` Liquibase `identity-core-5-invitations` dans `identity-core.changelog.xml`.

### TS-05.3 — Service `DefaultWorkspaceInvitationService` (US-05.1, US-05.2, US-05.3)
- **Statut :** ✅ Terminé
- **Dépôt / branche :** `myfamilybudget-domain-identity` (`multi_users`)
- **Commit prévu :** `feat(identity): implémente la création, acceptation et révocation d'invitations`
- **Règles :**
  - `createInvitation` : refuse si `userRepository.existsByEmail(email)`, refuse si quota fenêtre glissante 24 h atteint (`InvitationLimitExceededException`), révoque automatiquement un éventuel doublon `PENDING`, émet un jeton opaque hashé SHA-256 valable 7 jours, audit `INVITATION_CREATED`, retourne `CreatedInvitation(invitation, rawToken)`.
  - `acceptInvitation` : vérifie existence, statut `PENDING` et non-expiration (marque `EXPIRED` si dépassée), vérifie l'égalité exacte d'adresse e-mail (`InvitationEmailMismatchException`), crée l'utilisateur (non vérifié tant que non validé) et le rattache au Workspace de l'invitation dans la même transaction, marque `ACCEPTED`, audit `INVITATION_ACCEPTED`.
  - `revokeInvitation` : vérifie appartenance au Workspace et statut `PENDING`, passe à `REVOKED`, audit `INVITATION_REVOKED`.
  - `listInvitations` : retourne la liste des invitations avec statut `EXPIRED` reflété si la date limite est dépassée.

### TS-05.4 — Tests unitaires et installation locale Maven (US-05.1 à US-05.3)
- **Statut :** ✅ Terminé
- **Dépôt / branche :** `myfamilybudget-domain-identity` (`multi_users`)
- **Commit prévu :** `test(identity): couvre la création, le quota, l'acceptation et la révocation d'invitations`
- **Tests (`DefaultWorkspaceInvitationServiceTest`) :** création réussie, refus compte existant, quota 2/24h dépassé puis réouvert après 24h, révocation automatique de doublon `PENDING`, acceptation réussie, refus e-mail différent, refus jeton expiré/révoqué/déjà accepté, révocation manuelle.

## 4. Journal d'avancement

| Date | Événement | Dépôt / Commit |
|---|---|---|
| 2026-12-30 | Création du document de suivi et découpage d'EPIC-05 en 3 User Stories (US-05.1 à US-05.3). | `MyFamilyBudget` / `8c5b8578` |
| 2026-12-30 | Découpage des 3 User Stories en 4 Technical Stories (TS-05.1 à TS-05.4). | `MyFamilyBudget` / `95cfa99d` |
| 2026-12-30 | TS-05.1 terminée : package `invitation` dans `identity-api` + événements d'audit. | `identity` / `2bbac9e` |
| 2026-12-30 | TS-05.2 terminée : `WorkspaceInvitationEntity`, repository, store JPA et `changeSet` Liquibase `identity-core-5-invitations`. | `identity` / `d0e8a1a` |
| 2026-12-30 | TS-05.3 terminée : `DefaultWorkspaceInvitationService` (quota 2/24h glissantes, révocation doublon `PENDING`, acceptation stricte, audit). | `identity` / `943648f` |
| 2026-12-30 | TS-05.4 terminée : `DefaultWorkspaceInvitationServiceTest` (3/3), total `identity` 24/24 tests verts (`mvn -o clean install` OK). EPIC-05 clôturée. | `identity` / commit TS-05.4 |

## 5. Couplage restant à réaliser dans `MyFamilyBudget`

- [ ] Câbler `createInvitation(...)` sur `EmailOutboxPort` (`back/infra-mail`) pour envoyer le lien d'invitation par e-mail (en construisant l'URL avec `rawToken`).
- [ ] Exposer les endpoints REST d'invitation (`POST`, `GET`, `DELETE`, `POST /accept`) dans `back/web` (actifs uniquement en `MULTI_USER`).
