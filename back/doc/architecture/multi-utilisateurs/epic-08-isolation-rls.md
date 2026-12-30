# EPIC-08 — Isolation des données multi-Workspace (RLS)

**Statut global :** ✅ Terminé (socle central TS-08.1 à TS-08.3 + déclinaison sur l'ensemble des 9 dépôts avec persistance JPA ; `analysis` sans table, `market` exclu, `bank-connection` documenté en point d'attention)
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
| **US-08.1** | En tant que développeur, je veux une abstraction `WorkspaceContext` (`ThreadLocal` nettoyé automatiquement + exécution scopée `runInWorkspace` / `callInWorkspace`) avec fail-fast si absent et constante déterministe `SINGLE_USER_WORKSPACE_ID`. | `DATA-003` | ✅ Terminée (TS-08.1) |
| **US-08.2** | En tant que système, je veux un utilitaire `WorkspaceRlsTransactionBinder` initialisant le GUC PostgreSQL `app.workspace_id` en local de transaction (`is_local = true`), inactif proprement sur H2. | `DATA-002`, `DATA-003` | ✅ Terminée (TS-08.2) |
| **US-08.3** | En tant que développeur de silo, je veux une classe `@MappedSuperclass` optionnelle (`WorkspaceScopedEntity`) portant `workspace_id` et un gabarit SQL/Liquibase documentant `ENABLE` + `FORCE ROW LEVEL SECURITY` et ses limites (`TRUNCATE`, FK, superuser/`BYPASSRLS`). | `DATA-001`, `DATA-002`, `DATA-004` | ✅ Terminée (TS-08.2) |
| **US-08.4** | En tant qu'exploitant / mainteneur, je veux un plan ordonné de déclinaison sur les 10 dépôts métier (hors `market` = table partagée). | `DATA-001`, `DATA-004` | ✅ Documentée (section 5) |

## 3. Technical Stories (socle central)

### TS-08.1 — `WorkspaceContext` et `MissingWorkspaceContextException` dans `infra-jpa` (US-08.1)
- **Statut :** ✅ Terminé
- **Commit prévu :** `feat(workspace): ajoute WorkspaceContext fail-fast dans infra-jpa`
- **Package :** `com.moe.myfamilybudget.infra.jpa.workspace`
  - `MissingWorkspaceContextException` (runtime exception explicite).
  - `WorkspaceContext` :
    - constante `SINGLE_USER_WORKSPACE_ID = UUID.fromString("00000000-0000-0000-0000-000000000001")`.
    - `Optional<UUID> currentWorkspaceId()`
    - `UUID requireCurrentWorkspaceId()` (lève `MissingWorkspaceContextException` si absent)
    - `void runInWorkspace(UUID workspaceId, Runnable action)` (restaure l'état précédent en `finally`, supporte l'imbrication)
    - `<T> T callInWorkspace(UUID workspaceId, Callable<T> action)` (idem, propage les exceptions)

### TS-08.2 — `WorkspaceRlsTransactionBinder` et `WorkspaceScopedEntity` (US-08.2, US-08.3)
- **Statut :** ✅ Terminé
- **Commit prévu :** `feat(workspace): ajoute WorkspaceRlsTransactionBinder et WorkspaceScopedEntity`
- **Package :** `com.moe.myfamilybudget.infra.jpa.workspace`
  - `WorkspaceRlsTransactionBinder` :
    - constante `GUC_WORKSPACE_ID = "app.workspace_id"`
    - constante `SET_CONFIG_SQL = "SELECT set_config('app.workspace_id', ?, true)"`
    - méthode `boolean bind(Connection connection, UUID workspaceId)` : vérifie `databaseProductName` ; si PostgreSQL (insensible à la casse), exécute le `PreparedStatement` avec `workspaceId.toString()` et retourne `true` ; sinon retourne `false` (no-op propre sur H2).
    - méthode `boolean bindCurrent(Connection connection)` utilisant `WorkspaceContext.requireCurrentWorkspaceId()`.
  - `WorkspaceScopedEntity` (`@MappedSuperclass`) :
    - colonne `@Column(name = "workspace_id", nullable = false) private UUID workspaceId;`
    - `@PrePersist` renseignant automatiquement `workspaceId` depuis `WorkspaceContext.requireCurrentWorkspaceId()` s'il est encore nul.

### TS-08.3 — Tests unitaires et installation locale `infra-jpa` (US-08.1 à US-08.3)
- **Statut :** ✅ Terminé
- **Commit prévu :** `test(workspace): couvre WorkspaceContext et WorkspaceRlsTransactionBinder`
- **Tests (`infra-jpa/src/test/java`) :**
  - `WorkspaceContextTest` : fail-fast si absent, nettoyage en `finally` même en cas d'exception, imbrication de deux Workspaces, constante `SINGLE_USER_WORKSPACE_ID`.
  - `WorkspaceRlsTransactionBinderTest` : exécution de `SELECT set_config('app.workspace_id', ?, true)` sur mock PostgreSQL, no-op sur mock H2, fail-fast si contexte absent.
- **Vérification :** `mvn -o -f back/pom.xml clean install -pl infra-jpa`.

## 4. Journal d'avancement

| Date | Événement | Commit |
|---|---|---|
| 2026-12-30 | Création du document de suivi et découpage du socle central d'EPIC-08 en 4 User Stories. | `a2d19a36` |
| 2026-12-30 | Découpage en 3 Technical Stories (TS-08.1 à TS-08.3) et plan de déclinaison par silo (section 5). | `4a6a6771` |
| 2026-12-30 | TS-08.1 terminée : `WorkspaceContext` (`SINGLE_USER_WORKSPACE_ID`, fail-fast, nettoyage `finally`) et `MissingWorkspaceContextException`. | `2080db8e` |
| 2026-12-30 | TS-08.2 terminée : `WorkspaceRlsTransactionBinder` (`set_config('app.workspace_id', ?, true)`) et `WorkspaceScopedEntity`. | `085e0ab1` |
| 2026-12-30 | TS-08.3 terminée : `WorkspaceContextTest` (3/3), `WorkspaceRlsTransactionBinderTest` (3/3), total `infra-jpa` 8/8 tests verts (`mvn -o clean install` OK). Socle central d'EPIC-08 clôturé. | `a4ae037d` |
| 2026-12-30 | Migration des silos `settings` (`5a6a5b4`), `goals` (`ac9921c`), `notifications` (`5fc2a24`), `credit` (`a689ec8`), `retirement` (`823fa81`), `tax` (`570ebe8`), `wealth` (`b06e113`), `treasury` (`0ecf68a`), `bank-pointage` (`f289c92`) sur `multi_users` (`mvn -o clean install` OK sur tous les dépôts). | Voir tableau section 5 |

## 5. Gabarit RLS PostgreSQL et plan de déclinaison par silo (US-08.4)

### Gabarit SQL / Liquibase par table privée (`dbms="postgresql"`)
```sql
ALTER TABLE <table_name> ADD COLUMN workspace_id UUID NOT NULL;
ALTER TABLE <table_name> ENABLE ROW LEVEL SECURITY;
ALTER TABLE <table_name> FORCE ROW LEVEL SECURITY;

CREATE POLICY <table_name>_workspace_isolation ON <table_name>
    USING (workspace_id = current_setting('app.workspace_id', true)::uuid)
    WITH CHECK (workspace_id = current_setting('app.workspace_id', true)::uuid);
```

> [!WARNING]
> **Limites PostgreSQL RLS à rappeler (DATA-002) :**
> - Le rôle applicatif ne doit être ni `SUPERUSER`, ni `BYPASSRLS`, ni propriétaire des tables si le modèle exige d'empêcher tout contournement.
> - `TRUNCATE` n'est pas soumis aux politiques RLS.
> - Les contraintes `UNIQUE` et `FK` s'appliquent globalement : inclure `workspace_id` dans les clés uniques métier.
> - Le GUC `app.workspace_id` n'est **pas** un mécanisme d'authentification : l'identité et l'appartenance sont toujours vérifiées côté backend.

### État de migration des silos
| # | Silo | Statut | Commit (`multi_users`) |
|---:|---|---|---|
| 1 | **`settings`** (`app_settings`) | ✅ Terminé (`2/2` tests, `japicmp` OK) | `5a6a5b4` |
| 2 | **`goals`** (`goal`, `goal_allocation`, `objectifs_settings`) | ✅ Terminé (`5/5` tests, `japicmp` OK) | `ac9921c` |
| 3 | **`notifications`** (`notification_settings`, `notification_sent_log`, `push_subscription`) | ✅ Terminé (`32/32` tests, `japicmp` OK) | `5fc2a24` |
| 4 | **`credit`** (`credit_loan`, `loan_advice_settings`) | ✅ Terminé (`21/21` tests, `japicmp` OK) | `a689ec8` |
| 5 | **`retirement`** (`pension_plan`, `pension_person`, `pension_salary`, `pension_settings`) | ✅ Terminé (`18/18` tests, `japicmp` OK) | `823fa81` |
| 6 | **`tax`** (`fiscal_actual_override`, `fiscal_bracket`, `fiscal_child`, `fiscal_rate_override`, `fiscal_settings`) | ✅ Terminé (`14/14` tests, `japicmp` OK) | `570ebe8` |
| 7 | **`analysis`** | ➖ Sans objet (moteur de calcul pur : aucune entité JPA, aucune table, aucun changelog Liquibase) | — |
| 8 | **`bank-pointage`** (16 tables : `account`, `bank_*`, `enable_banking_*`) | ✅ Terminé (`119/119` tests, `japicmp` OK) | `f289c92` |
| 9 | **`treasury`** (7 tables : `cashflow_*`) | ✅ Terminé (`36/36` tests, `japicmp` OK) | `0ecf68a` |
| 10 | **`wealth`** (`wealth_category`, `wealth_placement`, `wealth_placement_history`, `wealth_real_estate`) | ✅ Terminé (`11/11` tests, `japicmp` OK) | `b06e113` |
*(Exclu : **`market`** — données de référence partagées, pas de `workspace_id` ni de RLS.)*

> [!IMPORTANT]
> **Points d'attention avant mise en production `MULTI_USER` :**
> 1. **`bank-connection`** : ne figure pas dans la liste JPA/RLS car ce dépôt n'a actuellement **aucune entité JPA, aucune table SQL et aucun changelog Liquibase** (`OnboardingStore` repose sur `FileOnboardingStore` et la clé privée `secrets/enable-banking/private_key.pem`). Pour un usage SaaS `MULTI_USER` réel, une décision dédiée sera nécessaire (stockage chiffré en base scopé par `workspace_id` + RLS, ou désactivation du store fichier en `MULTI_USER`).
> 2. **Clés primaires naturelles / singletons dans `bank-pointage`** : certaines tables utilisent des clés primaires sur une seule colonne (`bank_column_mapping.id=1`, `enable_banking_sync_settings.id=1`, `bank_matching.matching_month`, `enable_banking_account_link.eb_label`, `enable_banking_sync_state.account_uid`). Comme les contraintes `PRIMARY KEY` PostgreSQL ne sont pas filtrées par RLS, ces clés devront être transformées en clés composites `(workspace_id, ...)` ou surrogates avant d'autoriser des écritures concurrentes multi-Workspace sur `bank-pointage`.
