# EPIC-09 — Import / export entre déploiements

**Statut global :** 🟡 Cadrage validé — découpage en User Stories effectué (30/12/2026)
**Dépôt cible :** `MyFamilyBudget` (`back/application`, branche `multi_users`)
**Exigences couvertes :** `MIG-001`, `MIG-002`, `MIG-003`
**Scope Conventional Commits :** `import-export`
**Documents de référence :**
- [36-backlog-multi-utilisateurs-mfb.md](../36-backlog-multi-utilisateurs-mfb.md) (v4)
- [37-decoupage-epics-multi-utilisateurs.md](../37-decoupage-epics-multi-utilisateurs.md) (v3)

## 1. Décisions actées pour EPIC-09 (30/12/2026)

| # | Sujet | Décision retenue |
|---|---|---|
| Q1 | Format d'export & rétrocompatibilité | **Option A** : Enveloppe JSON versionnée (`schemaVersion: "1.0"`, `exportedAt`, `sourceMode`, `data`) + lecture rétrocompatible du format brut historique (`BudgetDataDto`). |
| Q2 | Portée de la réallocation des identifiants | **Option A** : Remappeur central `WorkspaceSnapshotIdRemapper` côté `back/application` (principe D1 respecté, réutilise les ports `replace(...)` existants des silos sans modifier les 9 dépôts satellites). |
| Q3 | Erreurs de validation sur références internes | **Option A** : **Fail-fast** avant toute écriture — retourne une liste d'erreurs explicites et n'écrit rien en base. |
| Q4 | Mode d'écriture à l'import | **Option A** : Remplacement complet atomique du Workspace cible, **avec avertissement explicite / confirmation préalable (`confirmReplace`)** informant l'utilisateur que les données actuelles seront potentiellement perdues. |

## 2. User Stories

| ID | User Story | Exigences couvertes | Statut |
|---|---|---|---|
| **US-09.1** | En tant qu'utilisateur, je veux exporter l'intégralité de mon Workspace dans une enveloppe JSON versionnée (`schemaVersion`, `exportedAt`, `sourceMode`, `data`) sans aucun secret, session ni identifiant technique réutilisable. | `MIG-001` | ⚪ À faire |
| **US-09.2** | En tant que système, je veux valider le format, la `schemaVersion` (en acceptant aussi le format historique brut) et la cohérence des références internes **avant toute écriture**, et lever des erreurs explicites en cas d'anomalie. | `MIG-002` | ⚪ À faire |
| **US-09.3** | En tant que système, je veux réallouer tous les identifiants locaux du JSON vers de nouveaux identifiants générés côté cible lors de l'import, en préservant toutes les relations intra- et inter-silos et en imposant le `workspace_id` courant. | `MIG-002` | ⚪ À faire |
| **US-09.4** | En tant qu'utilisateur, je veux être explicitement averti que l'import remplace les données actuelles de mon Workspace (risque de perte) et devoir confirmer cette opération atomique. | `MIG-002` | ⚪ À faire |
| **US-09.5** | En tant qu'exploitant / utilisateur, je veux une procédure documentée de migration manuelle `SINGLE_USER` → `MULTI_USER` (sauvegarde préalable, export, import, confirmation, absence de conversion automatique sur changement de `MYFAMILYBUDGET_DEPLOYMENT_MODE`). | `MIG-003` | ⚪ À faire |

## 3. Journal d'avancement

| Date | Événement | Commit |
|---|---|---|
| 2026-12-30 | Création du document de suivi, décisions Q1–Q4 actées et découpage en 5 User Stories (US-09.1 à US-09.5). | En cours |
