# EPIC-03 — Authentification et sécurité du compte

**Statut global :** 🟡 En cours de cadrage (User Stories validées)
**Dépôt principal :** `myfamilybudget-domain-identity` (`D:\Depots\MyFamilyBudgetApplication\back\identity`, branche `multi_users`)
**Dépôt secondaire (couplage à suivre) :** `MyFamilyBudget` (`back/web`, `back/bootstrap`)
**Exigences couvertes :** `AUTH-001` à `AUTH-005`
**Scope Conventional Commits :** `identity`
**Documents de référence :**
- [36-backlog-multi-utilisateurs-mfb.md](../36-backlog-multi-utilisateurs-mfb.md) (v4)
- [37-decoupage-epics-multi-utilisateurs.md](../37-decoupage-epics-multi-utilisateurs.md) (v3)

## 1. Décisions actées pour EPIC-03 (30/12/2026)

| # | Sujet | Décision retenue |
|---|---|---|
| Q1 | Périmètre `identity` vs `MyFamilyBudget` | Livrer tout le cœur métier/sécurité (`AUTH-001` à `AUTH-005`) dans `myfamilybudget-domain-identity`. Le couplage HTTP/Spring Security côté `MyFamilyBudget` est tracé explicitement en section **5** ci-dessous pour ne pas être oublié dès que `bank-connection:0.2.0-SNAPSHOT` sera disponible en local/CI. |
| Q2 | Hashage des mots de passe | **`Argon2id`** (OWASP : mémoire 19 Mo, 2 itérations, parallélisme 1) derrière le port `PasswordHasherPort` avec préfixe `{argon2}` permettant une future migration transparente à la connexion sans forcer de changement de mot de passe. |
| Q3 | Durées par défaut (configurables) | Inactivité session : **30 min** ; expiration absolue session : **24 h** ; lien validation e-mail : **24 h** ; lien reset mot de passe : **1 h**. |
| Q4 | MFA optionnelle (`AUTH-004`) | **TOTP RFC 6238** en Java pur (HMAC-SHA1, 6 chiffres, fenêtre 30 s, tolérance ±1 pas, URI `otpauth://...`) + **8 codes de récupération** à usage unique stockés hashés. |

## 2. User Stories

| ID | User Story | Exigences couvertes | Statut |
|---|---|---|---|
| **US-03.1** | En tant qu'utilisateur, je veux créer un mot de passe conforme à une politique robuste (hashé en `Argon2id` avec préfixe d'algorithme) et me connecter par e-mail / mot de passe avec erreurs non énumérantes et limitation des tentatives répétées. | `AUTH-001` | ⚪ À découper |
| **US-03.2** | En tant que nouvel utilisateur, je veux recevoir un lien de validation d'e-mail à usage unique et durée limitée (jeton aléatoire stocké hashé SHA-256) ; un renvoi invalide les anciens jetons et le compte ne devient actif qu'après validation. | `AUTH-002` | ⚪ À découper |
| **US-03.3** | En tant qu'utilisateur, je veux réinitialiser mon mot de passe via un lien à usage unique et durée limitée (sans révéler si l'adresse existe), avec révocation automatique de mes sessions actives après changement. | `AUTH-001`, `AUTH-003` | ⚪ À découper |
| **US-03.4** | En tant qu'utilisateur connecté, je veux des sessions opaques stockées hashées (expiration d'inactivité 30 min / absolue 24 h), la déconnexion, la révocation globale de mes autres sessions, et la révocation automatique lors d'un changement de mot de passe ou d'e-mail. | `AUTH-003`, `AUTH-005` | ⚪ À découper |
| **US-03.5** | En tant qu'utilisateur, je veux pouvoir activer/désactiver optionnellement une MFA TOTP (RFC 6238) avec 8 codes de récupération à usage unique stockés hashés. | `AUTH-004` | ⚪ À découper |
| **US-03.6** | En tant qu'exploitant, je veux un journal d'audit des événements de sécurité (connexion, échec répété, révocation, changement de mot de passe/e-mail, activation/désactivation MFA) sans jamais journaliser de mot de passe, jeton ni secret SMTP. | `AUTH-005` | ⚪ À découper |

## 3. Journal d'avancement

| Date | Événement | Dépôt / Commit |
|---|---|---|
| 2026-12-30 | Création du document de suivi et découpage d'EPIC-03 en 6 User Stories (US-03.1 à US-03.6). | `MyFamilyBudget` *(à venir)* |
