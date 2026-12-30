# EPIC-08 (Pilote) — Isolation RLS du silo `settings`

**Statut global :** ✅ Terminée (pilote validé, `japicmp` vert, 2/2 tests d'isolation verts, installé en `.m2`)
**Dépôt cible :** `myfamilybudget-domain-settings` (`D:\Depots\MyFamilyBudgetApplication\back\settings`, branche `multi_users`)
**Exigences couvertes :** `DATA-001` à `DATA-004`
**Scope Conventional Commits :** `workspace`

## 1. Objectif du pilote
Valider de bout en bout le gabarit défini dans [epic-08-isolation-rls.md](epic-08-isolation-rls.md) sur le silo le plus simple (`app_settings` — 1 table) :
- `AppSettingsEntity` étend `WorkspaceScopedEntity` (`workspace_id UUID NOT NULL` + contrainte unique par Workspace).
- `AppSettingsRepository` expose `findByWorkspaceId(UUID workspaceId)`.
- `JpaAppSettingsStore` scope chaque lecture et écriture via `WorkspaceContext.requireCurrentWorkspaceId()`.
- `settings-core.changelog.xml` ajoute `workspace_id` + contrainte unique + politique PostgreSQL `ENABLE` / `FORCE ROW LEVEL SECURITY`.
- Test unitaire d'isolation entre deux Workspaces A et B.

## 2. Journal d'avancement

| Date | Événement | Dépôt / Commit |
|---|---|---|
| 2026-12-30 | Pilote `settings` terminé : `AppSettingsEntity`, `AppSettingsRepository`, `JpaAppSettingsStore`, Liquibase `settings-core-2` / `settings-core-3` (RLS PostgreSQL), test d'isolation A/B (2/2 OK), `japicmp` OK, installé en `.m2`. | `settings` / `5a6a5b4` |
