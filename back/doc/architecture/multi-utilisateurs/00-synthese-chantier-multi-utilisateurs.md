# Synthèse du chantier multi-utilisateurs MyFamilyBudget

**Date de clôture :** 30 décembre 2026
**Branche de travail dans tous les dépôts :** `multi_users` (aucun push effectué)
**Documents de référence :**
- [36-backlog-multi-utilisateurs-mfb.md](../36-backlog-multi-utilisateurs-mfb.md) (v4)
- [37-decoupage-epics-multi-utilisateurs.md](../37-decoupage-epics-multi-utilisateurs.md) (v3)

## 1. État global des 11 Epics

| Epic | Intitulé | Dépôt(s) | Document de suivi | Statut | Vérification |
|---|---|---|---|---|---|
| **EPIC-00** | Nouveau dépôt `identity` | `identity`, `MyFamilyBudget` (BOM) | [epic-00-depot-identity.md](epic-00-depot-identity.md) | ✅ Terminé | `mvn -o clean compile` OK |
| **EPIC-01** | Configuration de déploiement et secrets | `MyFamilyBudget` | [epic-01-configuration-deploiement.md](epic-01-configuration-deploiement.md) | ✅ Terminé | `14/14` tests + ZIP `.env` |
| **EPIC-02** | Fondations identité, comptes et Workspaces | `identity` | [epic-02-fondations-identite.md](epic-02-fondations-identite.md) | ✅ Terminé | `7/7` tests |
| **EPIC-03** | Authentification et sécurité (core) | `identity` | [epic-03-authentification-securite.md](epic-03-authentification-securite.md) | ✅ Terminé | `17/17` tests (`Argon2id`, TOTP) |
| **EPIC-04** | Sessions exclusives par Workspace | `identity` | [epic-04-sessions-exclusives.md](epic-04-sessions-exclusives.md) | ✅ Terminé | `21/21` tests (`@Version`) |
| **EPIC-05** | Invitations (quota 2 / 24h) | `identity` | [epic-05-invitations.md](epic-05-invitations.md) | ✅ Terminé | `24/24` tests |
| **EPIC-06** | Service d'envoi SMTP (`infra-mail`) | `MyFamilyBudget` | [epic-06-service-smtp.md](epic-06-service-smtp.md) | ✅ Terminé | `12/12` tests |
| **EPIC-07** | Suppression, départ, cycle de vie & RGPD | `identity` | [epic-07-cycle-de-vie.md](epic-07-cycle-de-vie.md) | ✅ Terminé | `28/28` tests (`4m`/`8m`/`23m`/`24m` + grâce `7j`) |
| **EPIC-08** | Isolation multi-Workspace & RLS | `MyFamilyBudget` (`infra-jpa`) + 9 silos | [epic-08-isolation-rls.md](epic-08-isolation-rls.md) | ✅ Terminé | `infra-jpa` `8/8` + tous silos verts |
| **EPIC-09** | Import / export JSON versionné | `MyFamilyBudget` (`application`) | [epic-09-import-export.md](epic-09-import-export.md) | ✅ Terminé | `35/35` tests + guide migration |
| **EPIC-10** | Tests RLS Testcontainers & OPS | `MyFamilyBudget` (`infra-jpa`, docs) | [epic-10-tests-ops.md](epic-10-tests-ops.md) | ✅ Terminé | `PostgresRlsIsolationIT` + guide OPS |

## 2. Silos métier migrés (EPIC-08)

| Silo | Commit (`multi_users`) | Tests |
|---|---|---:|
| `settings` | `5a6a5b4` | `2/2` OK |
| `goals` | `ac9921c` | `5/5` OK |
| `notifications` | `5fc2a24` | `32/32` OK |
| `credit` | `a689ec8` | `21/21` OK |
| `retirement` | `823fa81` | `18/18` OK |
| `tax` | `570ebe8` | `14/14` OK |
| `wealth` | `b06e113` | `11/11` OK |
| `treasury` | `0ecf68a` | `36/36` OK |
| `bank-pointage` | `f289c92` | `119/119` OK |

- `analysis` : moteur de calcul pur (aucune entité JPA, aucun changelog Liquibase).
- `market` : données de référence partagées (hors isolation Workspace).
- `bank-connection` : stockage fichier (`FileOnboardingStore`), à cadrer avant usage SaaS `MULTI_USER`.

## 3. Guides opérationnels produits

- [guide-migration-single-vers-multi-user.md](guide-migration-single-vers-multi-user.md)
- [guide-exploitation-ops.md](guide-exploitation-ops.md)

## 4. Actions restantes avant merge / production

Voir la checklist complète dans [guide-exploitation-ops.md](guide-exploitation-ops.md#4-checklist-pré-production-consolidée) (câblage `bootstrap`, Testcontainers PostgreSQL en CI, décision `bank-connection`, PK composites `bank-pointage`, recette SMTP Gmail/Zimbra).
