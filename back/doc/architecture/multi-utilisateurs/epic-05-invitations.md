# EPIC-05 — Invitations

**Statut global :** 🟡 En cours de cadrage (User Stories validées)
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
| **US-05.1** | En tant que membre d'un Workspace, je veux inviter une adresse e-mail inconnue de MFB (jeton unique hashé SHA-256 valable 7 jours), avec quota de 2 invitations par Workspace sur 24 h glissantes et révocation automatique d'un éventuel doublon `PENDING`. | `INV-001` | ⚪ À découper |
| **US-05.2** | En tant qu'invité, je veux accepter une invitation valide uniquement avec l'adresse e-mail exacte visée, créant mon compte et me rattachant atomiquement au Workspace de l'invitation ; toute invitation expirée, révoquée, acceptée ou d'une autre adresse est refusée. | `INV-002` | ⚪ À découper |
| **US-05.3** | En tant que membre d'un Workspace, je veux lister les invitations et leur état (`PENDING`, `ACCEPTED`, `EXPIRED`, `REVOKED`), révoquer une invitation en attente et tracer création, révocation et acceptation dans l'audit de sécurité. | `INV-003` | ⚪ À découper |

## 3. Journal d'avancement

| Date | Événement | Dépôt / Commit |
|---|---|---|
| 2026-12-30 | Création du document de suivi et découpage d'EPIC-05 en 3 User Stories (US-05.1 à US-05.3). | `MyFamilyBudget` *(à venir)* |
