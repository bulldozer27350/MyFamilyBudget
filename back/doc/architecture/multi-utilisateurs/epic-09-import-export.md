# EPIC-09 — Import / export entre déploiements

**Statut global :** ✅ Terminé (TS-09.1 à TS-09.5, `application`: `35/35` tests verts, installé dans `D:\.m2`)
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
| **US-09.1** | En tant qu'utilisateur, je veux exporter l'intégralité de mon Workspace dans une enveloppe JSON versionnée (`schemaVersion`, `exportedAt`, `sourceMode`, `data`) sans aucun secret, session ni identifiant technique réutilisable. | `MIG-001` | ✅ Terminée (TS-09.1, TS-09.4) |
| **US-09.2** | En tant que système, je veux valider le format, la `schemaVersion` (en acceptant aussi le format historique brut) et la cohérence des références internes **avant toute écriture**, et lever des erreurs explicites en cas d'anomalie. | `MIG-002` | ✅ Terminée (TS-09.2, TS-09.4) |
| **US-09.3** | En tant que système, je veux réallouer tous les identifiants locaux du JSON vers de nouveaux identifiants générés côté cible lors de l'import, en préservant toutes les relations intra- et inter-silos et en imposant le `workspace_id` courant. | `MIG-002` | ✅ Terminée (TS-09.3, TS-09.4) |
| **US-09.4** | En tant qu'utilisateur, je veux être explicitement averti que l'import remplace les données actuelles de mon Workspace (risque de perte) et devoir confirmer cette opération atomique. | `MIG-002` | ✅ Terminée (TS-09.4) |
| **US-09.5** | En tant qu'exploitant / utilisateur, je veux une procédure documentée de migration manuelle `SINGLE_USER` → `MULTI_USER` (sauvegarde préalable, export, import, confirmation, absence de conversion automatique sur changement de `MYFAMILYBUDGET_DEPLOYMENT_MODE`). | `MIG-003` | ✅ Terminée (TS-09.5) |

## 3. Technical Stories

### TS-09.1 — Enveloppe versionnée `WorkspaceSnapshotEnvelope` et `InvalidWorkspaceSnapshotException` (US-09.1, US-09.2)
- **Statut :** ✅ Terminé (`6c71cd50`)
- **Package :** `com.moe.myfamilybudget.application.snapshot` (déjà exporté dans `module-info.java`)
- **Classes :**
  - `WorkspaceSnapshotEnvelope` (record) :
    - `public static final String CURRENT_SCHEMA_VERSION = "1.0";`
    - champs : `String schemaVersion`, `Instant exportedAt`, `String sourceMode`, `BudgetDataDto data`.
    - garantit qu'aucun secret, session, mot de passe ou `workspace_id` n'est embarqué.
  - `InvalidWorkspaceSnapshotException` (runtime exception) portant `List<String> errors` explicites.

### TS-09.2 — Validateur fail-fast `WorkspaceSnapshotValidator` (US-09.2)
- **Statut :** ✅ Terminé (`6c71cd50`)
- **Package :** `com.moe.myfamilybudget.application.snapshot`
- **Responsabilités :**
  - `validateEnvelope(WorkspaceSnapshotEnvelope envelope)` : vérifie `envelope != null`, `schemaVersion` supportée (`"1.0"`), `data != null`.
  - `validateReferences(BudgetDataDto data)` : vérifie la cohérence interne des références non vides avant toute écriture :
    - `bankImport.transactions[].accountId` ∈ `bankImport.accounts[].id` (si `accounts` est présent ou `accountId` non vide)
    - `bankImport.pendingOperations[].accountId` ∈ `bankImport.accounts[].id`
    - `bankImport.pendingOperations[].linkedTxId` ∈ `bankImport.transactions[].id`
    - `bankImport.matchings[].links[].txIds[]` ∈ `bankImport.transactions[].id`
    - `bankImport.rules[].categoryId` ∈ `bankImport.categories[].id`
    - `bankImport.transactions[].categoryId` & `splits[].categoryId` ∈ `bankImport.categories[].id`
    - `placements[].categoryId` ∈ `assetCategories[].id`
    - `objectifs[].sourcePlacementId` & `objectifs[].allocations[].placementId` ∈ `placements[].id`
  - Lève `InvalidWorkspaceSnapshotException` avec la liste complète des erreurs détectées (fail-fast avant toute écriture).

### TS-09.3 — Remappeur d'identifiants locaux `WorkspaceSnapshotIdRemapper` (US-09.3)
- **Statut :** ✅ Terminé (`840418c8`)
- **Package :** `com.moe.myfamilybudget.application.snapshot`
- **Responsabilités :**
  - Traite les `id` du JSON uniquement comme des clés locales de corrélation au sein du document.
  - Alloue de nouveaux identifiants (UUID tronqué / préfixé compatible `VARCHAR(64)`) pour chaque entité et met à jour toutes les références associées :
    - `accounts` → `transactions.accountId`, `pendingOperations.accountId`
    - `assetCategories` → `placements.categoryId`
    - `bankImport.categories` → `rules.categoryId`, `transactions.categoryId`, `splits.categoryId`, `pendingOperations.categoryId`, `incomes.categoryId`, `charges.categoryId`
    - `bankImport.transactions` → `pendingOperations.linkedTxId`, `matchings.links.txIds`
    - `incomes`, `charges`, `oneoff`, `transfers`, `loans` → `pendingOperations.budgetLineId`, `splits.budgetLineId`, `matchings.links.budgetLineId`
    - `placements` → `objectifs.sourcePlacementId`, `objectifs.allocations.placementId`
    - Remap des identifiants autonomes (`rules`, `splits`, `pendingOperations`, `placement.history`, `realEstate`, `variableIncomes`, `variableOverrides`, `taxChildren`, `taxBrackets`, `objectifs`, `objectifs.allocations`).
  - L'objet retourné est un `BudgetDataDto` prêt à être passé à `GlobalBudgetSnapshotService.importSnapshot(...)` dans le `WorkspaceContext` courant.

### TS-09.4 — Orchestration `WorkspaceSnapshotTransferService` avec confirmation explicite (US-09.1 à US-09.4)
- **Statut :** ✅ Terminé (`840418c8`)
- **Package :** `com.moe.myfamilybudget.application.snapshot`
- **Méthodes :**
  - `WorkspaceSnapshotEnvelope exportEnvelope(String sourceMode)` : assemble le `BudgetDataDto` via `GlobalBudgetSnapshotService.export()` et l'enveloppe avec `schemaVersion = "1.0"`, `Instant.now()`, `sourceMode`.
  - `BudgetDataDto importEnvelope(WorkspaceSnapshotEnvelope envelope, boolean confirmReplace)` : exige `confirmReplace == true` (sinon lève `IllegalArgumentException` avertissant que les données actuelles du Workspace seront remplacées), valide via `WorkspaceSnapshotValidator`, remappe via `WorkspaceSnapshotIdRemapper`, puis délègue à `GlobalBudgetSnapshotService.importSnapshot(...)`.
  - `BudgetDataDto importLegacyPayload(BudgetDataDto legacyBody, boolean confirmReplace)` : rétrocompatibilité pour les anciens exports nus (`GET /budget`).
- **Tests unitaires :** `WorkspaceSnapshotTransferTest` (export sans secrets, rejet version inconnue, fail-fast références cassées, confirmation obligatoire, remapping complet intra/inter-silos sans collision d'ID).

### TS-09.5 — Guide de migration manuelle `SINGLE_USER` → `MULTI_USER` (US-09.5)
- **Statut :** ✅ Terminé
- **Fichier :** `back/doc/architecture/multi-utilisateurs/guide-migration-single-vers-multi-user.md`
- **Contenu :** sauvegarde préalable PostgreSQL/H2, export JSON versionné depuis `SINGLE_USER`, avertissement sur le remplacement atomique du Workspace cible, import confirmé dans `MULTI_USER`, rappel explicite qu'aucune conversion automatique ne se produit en changeant `MYFAMILYBUDGET_DEPLOYMENT_MODE`.

## 4. Journal d'avancement

| Date | Événement | Commit |
|---|---|---|
| 2026-12-30 | Création du document de suivi, décisions Q1–Q4 actées et découpage en 5 User Stories (US-09.1 à US-09.5). | `f9ae4f06` |
| 2026-12-30 | Rédaction des 5 Technical Stories (TS-09.1 à TS-09.5). | `506e289f` |
| 2026-12-30 | TS-09.1 & TS-09.2 terminées : `WorkspaceSnapshotEnvelope`, `InvalidWorkspaceSnapshotException`, `WorkspaceSnapshotValidator`. | `6c71cd50` |
| 2026-12-30 | TS-09.3 & TS-09.4 terminées : `WorkspaceSnapshotIdRemapper`, `WorkspaceSnapshotTransferService`, `WorkspaceSnapshotTransferTest` (`4/4` tests, total `application` `35/35` OK). | `840418c8` |
| 2026-12-30 | TS-09.5 terminée : guide de migration manuelle `SINGLE_USER` → `MULTI_USER` et clôture EPIC-09. | commit TS-09.5 |
