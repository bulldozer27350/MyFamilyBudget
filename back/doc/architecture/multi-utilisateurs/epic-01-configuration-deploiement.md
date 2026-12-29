# EPIC-01 — Configuration de déploiement et secrets

**Statut global :** 🟡 En cours de cadrage (User Stories validées)
**Dépôt cible :** `MyFamilyBudget`
**Exigences couvertes :** `DEP-001` à `DEP-004`, `CFG-001`, `CFG-002`
**Scope Conventional Commits :** `config`, `deploy`
**Documents de référence :**
- [36-backlog-multi-utilisateurs-mfb.md](../36-backlog-multi-utilisateurs-mfb.md) (v4)
- [37-decoupage-epics-multi-utilisateurs.md](../37-decoupage-epics-multi-utilisateurs.md) (v3)

> **Note de localisation des dépôts :** les dépôts de domaine (`myfamilybudget-domain-*`) sont situés dans `D:\Depots\MyFamilyBudgetApplication\back`. Le futur dépôt `myfamilybudget-domain-identity` sera également créé dans ce dossier et ajouté au `pom.xml` agrégateur présent à sa racine.

## 1. Décisions actées pour EPIC-01 (29/12/2026)

| # | Sujet | Décision retenue |
|---|---|---|
| Q1 | Convention de nommage | `myfamilybudget.deployment.mode` (propriété Spring) et `MYFAMILYBUDGET_DEPLOYMENT_MODE` (variable d'environnement), alignées sur le préfixe déjà utilisé dans `application.yml` et `.env.example`. |
| Q2 | Mode absent / vide / inconnu | **Fail-fast systématique** dans tous les profils (aucun défaut implicite, aucun basculement silencieux). La distribution portable (`zip` / `tar.gz`) embarque un fichier `.env` minimal contenant `MYFAMILYBUDGET_DEPLOYMENT_MODE=SINGLE_USER` (sans aucun secret), et un test automatique vérifie sa présence et sa valeur dans l'archive construite. |
| Q3 | Diagnostics non sensibles | Ajout de `spring-boot-starter-actuator` avec exposition minimale (`health`, `info`) et contribution du mode de déploiement actif dans `/actuator/info`, sans exposer d'environnement ni de secret. |
| Q4 | Emplacement du suivi | Un répertoire dédié `back/doc/architecture/multi-utilisateurs/` contenant un fichier de suivi par Epic. |
| Q5 | Couple `MULTI_USER` + H2 | Refusé au démarrage (fail-fast avec message explicite demandant PostgreSQL), sauf sous le profil Spring `test`. La console H2 est désactivée dès que `MULTI_USER` est actif. |

## 2. User Stories

| ID | User Story | Exigences couvertes | Statut |
|---|---|---|---|
| **US-01.1** | En tant qu'exploitant, je veux définir le mode de déploiement (`SINGLE_USER` / `MULTI_USER`) par configuration externe (`MYFAMILYBUDGET_DEPLOYMENT_MODE` / `myfamilybudget.deployment.mode`), avec validation stricte au démarrage et refus immédiat si la valeur est absente, vide ou inconnue. | `DEP-001`, `CFG-001` | ⚪ À découper |
| **US-01.2** | En tant qu'exploitant, je veux consulter le mode de déploiement actif via les informations de diagnostic non sensibles (`GET /actuator/info`) et dans les logs de démarrage, sans exposer aucun secret ni endpoint Actuator sensible. | `DEP-001`, `CFG-002` | ⚪ À découper |
| **US-01.3** | En tant que développeur ou exploitant, je veux garantir la compatibilité entre mode de déploiement et moteur de base de données (`SINGLE_USER` + H2, `SINGLE_USER` + PostgreSQL, `MULTI_USER` + PostgreSQL), refuser `MULTI_USER` + H2 hors profil `test`, et empêcher toute activation de la console H2 en `MULTI_USER`. | `DEP-002`, `DEP-003`, `DEP-004` | ⚪ À découper |
| **US-01.4** | En tant qu'exploitant Docker ou utilisateur portable, je veux disposer d'une distribution portable livrée avec un `.env` minimal (`SINGLE_USER`) vérifié par test automatique, d'une configuration Docker (`docker-compose.yml`, `docker-compose.prod.yml`) transmettant le mode sans secret dans l'image, et d'un `.env.example` documentant les variables sans secret réel. | `CFG-001`, `CFG-002` | ⚪ À découper |

## 3. Journal d'avancement

| Date | Événement | Commit |
|---|---|---|
| 2026-12-29 | Création du document de suivi et découpage d'EPIC-01 en 4 User Stories (US-01.1 à US-01.4). | *(à venir)* |
