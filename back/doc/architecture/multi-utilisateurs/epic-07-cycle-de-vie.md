# EPIC-07 — Suppression, départ et cycle de vie des comptes/Workspaces

**Statut global :** 🟡 En cours de cadrage (User Stories validées)
**Dépôt principal :** `myfamilybudget-domain-identity` (`D:\Depots\MyFamilyBudgetApplication\back\identity`, branche `multi_users`)
**Exigences couvertes :** `DEL-001` à `DEL-004`, `LIFE-001`, `LIFE-002` + conformité **RGPD / CNIL (art. 5.1.e)**
**Scope Conventional Commits :** `identity`
**Documents de référence :**
- [36-backlog-multi-utilisateurs-mfb.md](../36-backlog-multi-utilisateurs-mfb.md) (v4)
- [37-decoupage-epics-multi-utilisateurs.md](../37-decoupage-epics-multi-utilisateurs.md) (v3)

## 1. Décisions actées pour EPIC-07 (30/12/2026)

| # | Sujet | Décision retenue |
|---|---|---|
| Q1 | Purge définitive (`DEL-001`) | `purgeExpiredWorkspaces()` supprime physiquement les données `identity_*` du Workspace échu et retourne la liste des `workspaceId` purgés afin que `MyFamilyBudget` orchestre la purge des autres silos (principe D1). |
| Q2 | Calcul des mois (`LIFE-001`) | Calcul calendaire exact en UTC (`ZonedDateTime.plusMonths(...)`) piloté par `Clock`. |
| Q3 | Rebonds SMTP (`LIFE-002`) | État explicite `EmailDeliverabilityStatus` (`DELIVERABLE`, `UNREACHABLE`) + `emailUnreachableSince` sur `identity_user`. Ne déclenche **jamais** de suppression. |
| RGPD | Inactivité & conservation (CNIL / art. 5.1.e) | **Pas de conservation indéfinie** : rappels à **4 mois** et **8 mois**, **dernier avertissement à 23 mois** (1 mois avant suppression), puis **à 24 mois d'inactivité** le compte entre automatiquement dans la procédure de suppression avec **délai de grâce de 7 jours** (réinitialisé à toute reconnexion). Tous ces seuils sont configurables dans `LifecyclePolicy`. |

## 2. User Stories

| ID | User Story | Exigences couvertes | Statut |
|---|---|---|---|
| **US-07.1** | En tant que membre d'un Workspace, je veux demander la suppression du Workspace (délai de grâce de **7 jours**, statut `PENDING_DELETION` + date prévue) et permettre à **tout membre** d'annuler la demande pendant le délai, avec audit et retour des membres à notifier. | `DEL-001`, `DEL-004` | ⚪ À découper |
| **US-07.2** | En tant qu'utilisateur, je veux supprimer mon compte ou quitter mon Workspace partagé : si je suis seul membre, le Workspace entre en grâce de 7 jours ; sinon, mon compte et mon association sont supprimés immédiatement sans impacter les autres membres. | `DEL-002`, `DEL-003` | ⚪ À découper |
| **US-07.3** | En tant que système, je veux purger définitivement les Workspaces dont le délai de grâce de 7 jours est échu (retournant les `workspaceId` purgés) et libérer les adresses e-mail supprimées. | `DEL-001`, `DEL-002`, `DEL-004` | ⚪ À découper |
| **US-07.4** | En tant que système conforme RGPD/CNIL, je veux émettre de façon idempotente les rappels d'inactivité (**4 mois**, **8 mois**, **avertissement final à 23 mois**) et déclencher à **24 mois** la suppression automatique avec délai de grâce de 7 jours (cycle réinitialisé à chaque reconnexion). | `LIFE-001`, RGPD | ⚪ À découper |
| **US-07.5** | En tant que système, je veux marquer une adresse e-mail comme non joignable (`UNREACHABLE`) suite à un rebond SMTP sans jamais déclencher de suppression de compte ni de données financières. | `LIFE-002` | ⚪ À découper |

## 3. Journal d'avancement

| Date | Événement | Dépôt / Commit |
|---|---|---|
| 2026-12-30 | Création du document de suivi et découpage d'EPIC-07 en 5 User Stories intégrant la limite RGPD/CNIL de 24 mois d'inactivité. | `MyFamilyBudget` *(à venir)* |
