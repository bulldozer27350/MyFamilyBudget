# EPIC-07 — Suppression, départ et cycle de vie des comptes/Workspaces

**Statut global :** ✅ Terminée (TS-07.1 à TS-07.4 implémentées, 28/28 tests verts dans `identity`)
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
| **US-07.1** | En tant que membre d'un Workspace, je veux demander la suppression du Workspace (délai de grâce de **7 jours**, statut `PENDING_DELETION` + date prévue) et permettre à **tout membre** d'annuler la demande pendant le délai, avec audit et retour des membres à notifier. | `DEL-001`, `DEL-004` | ✅ Terminée (TS-07.1, TS-07.3) |
| **US-07.2** | En tant qu'utilisateur, je veux supprimer mon compte ou quitter mon Workspace partagé : si je suis seul membre, le Workspace entre en grâce de 7 jours ; sinon, mon compte et mon association sont supprimés immédiatement sans impacter les autres membres. | `DEL-002`, `DEL-003` | ✅ Terminée (TS-07.1, TS-07.3) |
| **US-07.3** | En tant que système, je veux purger définitivement les Workspaces dont le délai de grâce de 7 jours est échu (retournant les `workspaceId` purgés) et libérer les adresses e-mail supprimées. | `DEL-001`, `DEL-002`, `DEL-004` | ✅ Terminée (TS-07.2, TS-07.3) |
| **US-07.4** | En tant que système conforme RGPD/CNIL, je veux émettre de façon idempotente les rappels d'inactivité (**4 mois**, **8 mois**, **avertissement final à 23 mois**) et déclencher à **24 mois** la suppression automatique avec délai de grâce de 7 jours (cycle réinitialisé à chaque reconnexion). | `LIFE-001`, RGPD | ✅ Terminée (TS-07.1, TS-07.3) |
| **US-07.5** | En tant que système, je veux marquer une adresse e-mail comme non joignable (`UNREACHABLE`) suite à un rebond SMTP sans jamais déclencher de suppression de compte ni de données financières. | `LIFE-002` | ✅ Terminée (TS-07.1, TS-07.2, TS-07.3) |

## 3. Technical Stories

### TS-07.1 — Contrats, modèles et ports cycle de vie dans `identity-api` (US-07.1 à US-07.5)
- **Statut :** ✅ Terminé
- **Dépôt / branche :** `myfamilybudget-domain-identity` (`multi_users`)
- **Commit prévu :** `feat(identity): ajoute les contrats de cycle de vie, suppression et RGPD`
- **Package `com.moe.myfamilybudget.domain.identity.api.lifecycle` :**
  - `EmailDeliverabilityStatus` : `DELIVERABLE`, `UNREACHABLE`.
  - `InactivityReminderStage` : `NONE`, `REMINDER_4M`, `REMINDER_8M`, `FINAL_WARNING_23M`, `DELETION_TRIGGERED_24M`.
  - `LifecyclePolicy` : record (`Duration deletionGracePeriod = 7j`, `int firstReminderMonths = 4`, `int secondReminderMonths = 8`, `int finalWarningMonths = 23`, `int inactiveDeletionMonths = 24`).
  - `WorkspaceDeletionRequest` : record (`workspaceId`, `requestedByUserId` nullable si auto-RGPD, `requestedAt`, `scheduledDeletionAt`).
  - `InactivityAction` : record (`userId`, `email`, `stage`).
  - `AccountDeletionResult` : record (`boolean workspaceScheduledForDeletion`, `UUID workspaceId`, `Instant scheduledDeletionAt`, `boolean accountDeleted`).
  - `WorkspaceDeletionResult` : record (`UUID workspaceId`, `Instant scheduledDeletionAt`, `List<UUID> memberUserIdsToNotify`).
  - `AccountLifecycleService` (contrat).
  - Ajout dans `SecurityEventType` : `WORKSPACE_DELETION_REQUESTED`, `WORKSPACE_DELETION_CANCELLED`, `WORKSPACE_PURGED`, `ACCOUNT_DELETED`, `INACTIVITY_REMINDER_DUE`, `INACTIVITY_DELETION_TRIGGERED`, `EMAIL_MARKED_UNREACHABLE`.

### TS-07.2 — Colonnes cycle de vie JPA & migration Liquibase (US-07.3, US-07.4, US-07.5)
- **Statut :** ✅ Terminé
- **Dépôt / branche :** `myfamilybudget-domain-identity` (`multi_users`)
- **Commit prévu :** `feat(identity): ajoute les colonnes de cycle de vie et RGPD dans JPA et Liquibase`
- **Modifications (`identity-core`) :**
  - `IdentityUserEntity` : `email_deliverability_status`, `email_unreachable_since`, `inactivity_stage`, `last_inactivity_notice_at`.
  - `WorkspaceEntity` : `deletion_requested_at`, `deletion_requested_by_user_id`, `scheduled_deletion_at`.
  - `identity-core.changelog.xml` : `changeSet` `identity-core-6-lifecycle-rgpd`.

### TS-07.3 — Implémentation `DefaultAccountLifecycleService` (US-07.1 à US-07.5)
- **Statut :** ✅ Terminé
- **Dépôt / branche :** `myfamilybudget-domain-identity` (`multi_users`)
- **Commit prévu :** `feat(identity): implémente la suppression avec grâce et l'inactivité RGPD`
- Service pur/testable (ports dédiés en mémoire ou JPA) gérant :
  - `requestWorkspaceDeletion` / `cancelWorkspaceDeletion` (délai de grâce 7 j, retour des membres à notifier, audit).
  - `deleteAccountOrLeaveWorkspace` (seul membre → grâce 7 j sur le Workspace ; sinon suppression immédiate du compte + association sans toucher au Workspace).
  - `purgeExpiredWorkspaces` (suppression physique `identity_*` des Workspaces échus, retour de la liste des `workspaceId` purgés).
  - `evaluateInactivity` (calcul calendaire UTC exact : 4 m, 8 m, 23 m avertissement final, 24 m déclenchement suppression avec grâce de 7 j ; idempotent par `InactivityReminderStage`).
  - `resetInactivityOnLogin` (appelé à chaque connexion réussie).
  - `markEmailUnreachable` (met à jour `UNREACHABLE` sans jamais supprimer).

### TS-07.4 — Tests unitaires et installation locale Maven (US-07.1 à US-07.5)
- **Statut :** ✅ Terminé
- **Dépôt / branche :** `myfamilybudget-domain-identity` (`multi_users`)
- **Commit prévu :** `test(identity): couvre la suppression avec grâce, l'inactivité RGPD et les rebonds`
- **Tests (`DefaultAccountLifecycleServiceTest`) :** demande/annulation suppression Workspace, départ membre partagé vs dernier membre, purge après 7 j, cycle complet RGPD `4m → 8m → 23m → 24m` + idempotence + reset à la reconnexion, `markEmailUnreachable` sans suppression.

## 4. Journal d'avancement

| Date | Événement | Dépôt / Commit |
|---|---|---|
| 2026-12-30 | Création du document de suivi et découpage d'EPIC-07 en 5 User Stories intégrant la limite RGPD/CNIL de 24 mois d'inactivité. | `MyFamilyBudget` / `9a079f4a` |
| 2026-12-30 | Découpage des 5 User Stories en 4 Technical Stories (TS-07.1 à TS-07.4). | `MyFamilyBudget` / `b12b1ea8` |
| 2026-12-30 | TS-07.1 terminée : package `lifecycle` dans `identity-api` + événements d'audit RGPD/suppression. | `identity` / `55dab68` |
| 2026-12-30 | TS-07.2 terminée : colonnes cycle de vie/RGPD sur `IdentityUserEntity` et `WorkspaceEntity` + `changeSet` Liquibase `identity-core-6-lifecycle-rgpd`. | `identity` / `b3393e2` |
| 2026-12-30 | TS-07.3 terminée : `LifecycleStorePort` et `DefaultAccountLifecycleService` (grâce 7 j, purge, RGPD 4m/8m/23m/24m, rebonds SMTP). | `identity` / `dfa901c` |
| 2026-12-30 | TS-07.4 terminée : `DefaultAccountLifecycleServiceTest` (4/4), total `identity` 28/28 tests verts (`mvn -o clean install` OK). EPIC-07 clôturée. | `identity` / commit TS-07.4 |

## 5. Couplage restant à réaliser dans `MyFamilyBudget`

- [ ] Orchestrer la purge inter-silos lorsqu'`purgeExpiredWorkspaces()` retourne des `workspaceId` purgés.
- [ ] Planifier l'exécution périodique (`@Scheduled`) de `evaluateInactivity()` et `purgeExpiredWorkspaces()` et brancher les notifications e-mail sur `EmailOutboxPort` (`back/infra-mail`).
- [ ] Mettre à jour la politique de confidentialité affichée à l'inscription pour mentionner explicitement le délai d'inactivité de 24 mois et les avertissements préalables (obligation de transparence RGPD / CNIL).
