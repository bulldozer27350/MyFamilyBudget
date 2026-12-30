# EPIC-08 — Isolation des données multi-Workspace (RLS)

**Statut global :** 🟡 En cours de cadrage (User Stories validées — socle central)
**Dépôt cible (socle central) :** `MyFamilyBudget` (`back/infra-jpa`, branche `multi_users`)
**Dépôts cibles (déclinaison ultérieure) :** 10 dépôts métier (`market` exclu — politique « table partagée »)
**Exigences couvertes :** `DATA-001` à `DATA-004`
**Scope Conventional Commits :** `workspace`
**Documents de référence :**
- [36-backlog-multi-utilisateurs-mfb.md](../36-backlog-multi-utilisateurs-mfb.md) (v4)
- [37-decoupage-epics-multi-utilisateurs.md](../37-decoupage-epics-multi-utilisateurs.md) (v3)

## 1. Décisions actées pour EPIC-08 (30/12/2026)

| # | Sujet | Décision retenue |
|---|---|---|
| Q1 | Workspace implicite `SINGLE_USER` | UUID fixe déterministe `00000000-0000-0000-0000-000000000001` (`WorkspaceContext.SINGLE_USER_WORKSPACE_ID`). |
| Q2 | Contexte absent | **Fail-fast** : `WorkspaceContext.requireCurrentWorkspaceId()` lève `MissingWorkspaceContextException` si aucun Workspace n'est positionné (aucun fallback silencieux). |
| Q3 | Propagation PostgreSQL RLS | `WorkspaceRlsTransactionBinder` exécutant `SELECT set_config('app.workspace_id', ?, true)` dans la transaction courante sur PostgreSQL (no-op sur H2). |

## 2. User Stories (socle central)

| ID | User Story | Exigences couvertes | Statut |
|---|---|---|---|
| **US-08.1** | En tant que développeur, je veux une abstraction `WorkspaceContext` (`ThreadLocal` nettoyé automatiquement + exécution scopée `runInWorkspace` / `callInWorkspace`) avec fail-fast si absent et constante déterministe `SINGLE_USER_WORKSPACE_ID`. | `DATA-003` | ⚪ À découper |
| **US-08.2** | En tant que système, je veux un utilitaire `WorkspaceRlsTransactionBinder` initialisant le GUC PostgreSQL `app.workspace_id` en local de transaction (`is_local = true`), inactif proprement sur H2. | `DATA-002`, `DATA-003` | ⚪ À découper |
| **US-08.3** | En tant que développeur de silo, je veux une classe `@MappedSuperclass` optionnelle (`WorkspaceScopedEntity`) portant `workspace_id` et un gabarit SQL/Liquibase documentant `ENABLE` + `FORCE ROW LEVEL SECURITY` et ses limites (`TRUNCATE`, FK, superuser/`BYPASSRLS`). | `DATA-001`, `DATA-002`, `DATA-004` | ⚪ À découper |
| **US-08.4** | En tant qu'exploitant / mainteneur, je veux un plan ordonné de déclinaison sur les 10 dépôts métier (hors `market` = table partagée). | `DATA-001`, `DATA-004` | ⚪ À découper |

## 3. Journal d'avancement

| Date | Événement | Commit |
|---|---|---|
| 2026-12-30 | Création du document de suivi et découpage du socle central d'EPIC-08 en 4 User Stories. | *(à venir)* |
