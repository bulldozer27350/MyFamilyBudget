# EPIC-04 — Sessions exclusives par Workspace

**Statut global :** 🟡 En cours de cadrage (User Stories validées)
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
| **US-04.1** | En tant que membre d'un Workspace, je veux pouvoir acquérir la session exclusive de mon Workspace si aucune session active valide ne l'occupe, ou recevoir un refus explicite contenant les métadonnées non sensibles de la session détentrice. | `SESS-001` | ⚪ À découper |
| **US-04.2** | En tant que membre d'un Workspace, je veux pouvoir reprendre le contrôle du Workspace avec confirmation explicite (`forceReplace = true`), ce qui révoque l'ancienne session, trace l'événement et retourne l'ancien détenteur afin de pouvoir l'informer. | `SESS-001` | ⚪ À découper |
| **US-04.3** | En tant que système, je veux libérer automatiquement le Workspace lorsqu'une session active est révoquée, déconnectée ou expirée (inactivité ou expiration absolue). | `SESS-001` | ⚪ À découper |
| **US-04.4** | En tant que système, je veux garantir le verrouillage optimiste (`@Version`) sur `UserWorkspaceEntity` et `WorkspaceEntity` afin d'éviter toute corruption concurrente. | `SESS-002` | ⚪ À découper |

## 3. Journal d'avancement

| Date | Événement | Dépôt / Commit |
|---|---|---|
| 2026-12-30 | Création du document de suivi et découpage d'EPIC-04 en 4 User Stories (US-04.1 à US-04.4). | `MyFamilyBudget` *(à venir)* |
