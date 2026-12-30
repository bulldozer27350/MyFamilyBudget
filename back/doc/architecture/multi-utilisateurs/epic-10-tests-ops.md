# EPIC-10 — Tests, sécurité et exploitation transverses

**Statut global :** ✅ Terminé (TS-10.1 à TS-10.3 livrées ; exécution `PostgresRlsIsolationIT` à lancer en CI/en ligne avec Docker)
**Dépôt cible :** `MyFamilyBudget` (`back/infra-jpa`, `back/doc/architecture/multi-utilisateurs/`, branche `multi_users`)
**Exigences couvertes :** `TEST-001` à `TEST-004`, `OPS-001`, `OPS-002`
**Scope Conventional Commits :** `test`, `ops`, `docs`
**Documents de référence :**
- [36-backlog-multi-utilisateurs-mfb.md](../36-backlog-multi-utilisateurs-mfb.md) (v4)
- [37-decoupage-epics-multi-utilisateurs.md](../37-decoupage-epics-multi-utilisateurs.md) (v3)

## 1. Décisions actées pour EPIC-10 (30/12/2026)

| # | Sujet | Décision retenue |
|---|---|---|
| Q1 | Stratégie tests RLS PostgreSQL | **Option B** : Ajouter `org.testcontainers:postgresql` et `org.testcontainers:junit-jupiter` (versions gérées par `spring-boot-starter-parent:3.4.2`) dans `back/infra-jpa/pom.xml`, avec un test d'intégration Testcontainers PostgreSQL (`PostgresRlsIsolationIT`) et un garde-fou clair pour l'exécution hors-ligne / CI. |
| Q2 | Synthèse finale du chantier | **Option A** : Produire `00-synthese-chantier-multi-utilisateurs.md` récapitulant l'ensemble des 11 Epics, branches/commits, tests et points d'attention avant mise en production. |

## 2. User Stories

| ID | User Story | Exigences couvertes | Statut |
|---|---|---|---|
| **US-10.1** | En tant que développeur / CI, je veux un test d'intégration PostgreSQL réel (Testcontainers) vérifiant qu'un rôle applicatif non-superuser / non-`BYPASSRLS` ne peut lire ni écrire les lignes d'un autre Workspace grâce à `ENABLE` + `FORCE ROW LEVEL SECURITY` et `set_config('app.workspace_id', ..., true)`. | `TEST-001`, `DATA-002` | ✅ Terminée (TS-10.1) |
| **US-10.2** | En tant qu'exploitant, je veux une procédure de sauvegarde et restauration PostgreSQL (`OPS-001`) garantissant la cohérence comptes/Workspaces/données et la compatibilité avec le délai de grâce (7 jours) et la purge RGPD (24 mois). | `OPS-001` | ✅ Terminée (TS-10.2) |
| **US-10.3** | En tant qu'exploitant, je veux un guide d'observabilité et une checklist pré-production (`OPS-002`, `TEST-002` à `TEST-004`) couvrant Actuator, logs minimisés sans secrets, recette Gmail/Zimbra, et prérequis de merge/prod (`bank-connection`, PK composites `bank-pointage`, câblage `bootstrap`). | `OPS-002`, `TEST-002`, `TEST-003`, `TEST-004` | ✅ Terminée (TS-10.2) |
| **US-10.4** | En tant que mainteneur, je veux une synthèse globale `00-synthese-chantier-multi-utilisateurs.md` regroupant l'état de toutes les Epics (`EPIC-00` à `EPIC-10`) et les commits locaux par dépôt. | Transverse | ✅ Terminée (TS-10.3) |

## 3. Technical Stories

### TS-10.1 — Dépendances Testcontainers PostgreSQL et test `PostgresRlsIsolationIT` (US-10.1)
- **Statut :** ✅ Terminé (`add7d79a`)
- **Fichiers :**
  - `back/infra-jpa/pom.xml` : ajout en `<scope>test</scope>` de `org.testcontainers:postgresql`, `org.testcontainers:junit-jupiter` et `org.postgresql:postgresql` (versions managées par `spring-boot-starter-parent:3.4.2`).
  - `back/infra-jpa/src/test/java/com/moe/myfamilybudget/infra/jpa/workspace/PostgresRlsIsolationIT.java` :
    - annoté `@Tag("postgres-rls")` et `@Testcontainers(disabledWithoutDocker = true)`.
    - démarre `PostgreSQLContainer<>("postgres:16-alpine")`.
    - crée une table privée avec `workspace_id`, `ENABLE ROW LEVEL SECURITY`, `FORCE ROW LEVEL SECURITY` et `CREATE POLICY` alignée sur le gabarit EPIC-08.
    - crée un rôle applicatif dédié `mfb_app` (`LOGIN`, non-`SUPERUSER`, non-`BYPASSRLS`).
    - vérifie que via `WorkspaceRlsTransactionBinder.bind(conn, wsA)` : A ne voit que A, B ne voit que B, un `INSERT` avec `workspace_id = wsB` dans une transaction scopée `wsA` est rejeté (`WITH CHECK`), et sans GUC aucune ligne n'est visible.
- **Note build hors-ligne :** `org.testcontainers:postgresql` n'est pas pré-caché dans `D:\.m2` ; l'exécution de ce test en CI ou en local requiert un premier téléchargement Maven en ligne et un démon Docker actif.

### TS-10.2 — Guide d'exploitation : sauvegarde, restauration et observabilité (US-10.2, US-10.3)
- **Statut :** ✅ Terminé
- **Fichier :** `back/doc/architecture/multi-utilisateurs/guide-exploitation-ops.md`
- **Contenu :**
  - Procédure `pg_dump -Fc` / `pg_restore`, chiffrement, rétention compatible avec grâce 7 j + RGPD 24 mois (`OPS-001`).
  - Observabilité (`OPS-002`) : endpoints Actuator (`health,info`, `show-details: never`), suivi `mail_outbox`, tâches de rappels d'inactivité et de purge, journalisation d'audit sans secrets.
  - Recette SMTP manuelle Gmail (mot de passe d'application, quotas) / Zimbra (`TEST-003`).
  - Checklist pré-production consolidée (`bank-connection`, PK composites `bank-pointage`, câblage `identity-core` + `infra-mail` dans `bootstrap`, `bank-connection-api/core:0.2.0-SNAPSHOT` dans `.m2`).

### TS-10.3 — Synthèse globale du chantier multi-utilisateurs (US-10.4)
- **Statut :** ✅ Terminé
- **Fichier :** `back/doc/architecture/multi-utilisateurs/00-synthese-chantier-multi-utilisateurs.md`
- **Contenu :** tableau complet des 11 Epics (`EPIC-00` à `EPIC-10`), dépôts impactés, branches `multi_users`, commits clés, résultats de tests et points d'action restants avant merge/prod.

## 4. Journal d'avancement

| Date | Événement | Commit |
|---|---|---|
| 2026-12-30 | Création du document de suivi, décisions Q1–Q2 actées et découpage en User Stories (US-10.1 à US-10.4) et Technical Stories (TS-10.1 à TS-10.3). | `c47d8a9b` |
| 2026-12-30 | TS-10.1 terminée : `org.testcontainers:postgresql` + `junit-jupiter` + `PostgresRlsIsolationIT`. | `add7d79a` |
| 2026-12-30 | TS-10.2 & TS-10.3 terminées : `guide-exploitation-ops.md`, `00-synthese-chantier-multi-utilisateurs.md` et clôture d'EPIC-10. | commit final |
