# EPIC-03 — Authentification et sécurité du compte

**Statut global :** ✅ Socle `identity` terminé (TS-03.1 à TS-03.5, 17/17 tests verts) — couplage web/Spring Security tracé en section 5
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
| **US-03.1** | En tant qu'utilisateur, je veux créer un mot de passe conforme à une politique robuste (hashé en `Argon2id` avec préfixe d'algorithme) et me connecter par e-mail / mot de passe avec erreurs non énumérantes et limitation des tentatives répétées. | `AUTH-001` | ✅ Terminée (TS-03.1, TS-03.2) |
| **US-03.2** | En tant que nouvel utilisateur, je veux recevoir un lien de validation d'e-mail à usage unique et durée limitée (jeton aléatoire stocké hashé SHA-256) ; un renvoi invalide les anciens jetons et le compte ne devient actif qu'après validation. | `AUTH-002` | ✅ Terminée (TS-03.1, TS-03.2, TS-03.4) |
| **US-03.3** | En tant qu'utilisateur, je veux réinitialiser mon mot de passe via un lien à usage unique et durée limitée (sans révéler si l'adresse existe), avec révocation automatique de mes sessions actives après changement. | `AUTH-001`, `AUTH-003` | ✅ Terminée (TS-03.2, TS-03.3) |
| **US-03.4** | En tant qu'utilisateur connecté, je veux des sessions opaques stockées hashées (expiration d'inactivité 30 min / absolue 24 h), la déconnexion, la révocation globale de mes autres sessions, et la révocation automatique lors d'un changement de mot de passe ou d'e-mail. | `AUTH-003`, `AUTH-005` | ✅ Terminée (TS-03.3, TS-03.4) |
| **US-03.5** | En tant qu'utilisateur, je veux pouvoir activer/désactiver optionnellement une MFA TOTP (RFC 6238) avec 8 codes de récupération à usage unique stockés hashés. | `AUTH-004` | ✅ Terminée (TS-03.3, TS-03.4) |
| **US-03.6** | En tant qu'exploitant, je veux un journal d'audit des événements de sécurité (connexion, échec répété, révocation, changement de mot de passe/e-mail, activation/désactivation MFA) sans jamais journaliser de mot de passe, jeton ni secret SMTP. | `AUTH-005` | ✅ Terminée (TS-03.3, TS-03.4) |

## 3. Technical Stories

### TS-03.1 — Contrats, modèles et ports de sécurité dans `identity-api` (US-03.1 à US-03.6)
- **Statut :** ✅ Terminé
- **Dépôt / branche :** `myfamilybudget-domain-identity` (`multi_users`)
- **Commit prévu :** `feat(identity): ajoute les contrats d'authentification, sessions, MFA et audit`
- **Modèles & ports (`com.moe.myfamilybudget.domain.identity.api.auth`) :**
  - `TokenType` (`EMAIL_VERIFICATION`, `PASSWORD_RESET`) et `ActionToken` (`id`, `userId`, `type`, `tokenHash`, `expiresAt`, `consumedAt`, `createdAt`).
  - `UserSession` (`id`, `userId`, `tokenHash`, `createdAt`, `lastActivityAt`, `expiresAt`, `revokedAt`).
  - `MfaSettings` (`userId`, `enabled`, `totpSecretBase32`, `enabledAt`) + `MfaRecoveryCode` (`id`, `userId`, `codeHash`, `usedAt`, `createdAt`).
  - `SecurityEventType` (`LOGIN_SUCCESS`, `LOGIN_FAILURE`, `LOGIN_THROTTLED`, `LOGOUT`, `SESSION_REVOKED`, `ALL_OTHER_SESSIONS_REVOKED`, `EMAIL_VERIFIED`, `PASSWORD_CHANGED`, `EMAIL_CHANGED`, `MFA_ENABLED`, `MFA_DISABLED`, `MFA_RECOVERY_CODE_USED`) + `SecurityAuditEvent` (`id`, `userId` nullable, `eventType`, `occurredAt`, `detail` non sensible).
  - `AuthPolicy` (record de durées configurables : `idleSessionTimeout = 30 min`, `absoluteSessionTimeout = 24 h`, `emailVerificationTtl = 24 h`, `passwordResetTtl = 1 h`, `maxFailedAttempts = 5`, `lockoutDuration = 15 min`).
  - `PasswordHasherPort` (`hash`, `matches`, `needsRehash`), `ActionTokenRepositoryPort`, `UserSessionRepositoryPort`, `MfaRepositoryPort`, `SecurityAuditRepositoryPort`.
  - Exceptions : `InvalidCredentialsException`, `WeakPasswordException`, `InvalidOrExpiredTokenException`, `AccountNotVerifiedException`, `TooManyLoginAttemptsException`.

### TS-03.2 — `Argon2id`, politique mot de passe, jetons SHA-256 et anti-brute-force (US-03.1, US-03.2, US-03.3)
- **Statut :** ✅ Terminé
- **Dépôt / branche :** `myfamilybudget-domain-identity` (`multi_users`)
- **Commit prévu :** `feat(identity): implémente Argon2id, la politique mot de passe et les jetons à usage unique`
- **Dépendance :** `org.bouncycastle:bcprov-jdk18on` (version gérée par `myfamilybudget-bom`).
- **Composants (`identity-core`) :**
  - `Argon2PasswordHasher` : implémente `PasswordHasherPort` avec `Argon2Parameters.ARGON2_id` (sel aléatoire 16 octets, hash 32 octets, mémoire 19 Mo / 19456 Ko, 2 itérations, parallélisme 1), format `{argon2}$argon2id$...`, comparaison en temps constant (`MessageDigest.isEqual`), `needsRehash` détectant tout préfixe différent de `{argon2}` ou paramètres obsolètes.
  - `PasswordPolicyValidator` : longueur ≥ 12, au moins 1 minuscule, 1 majuscule, 1 chiffre, 1 caractère spécial, rejet de quelques mots de passe triviaux.
  - `OpaqueTokenService` : génération `SecureRandom` 32 octets encodée Base64 URL-safe sans padding, hash SHA-256 hexadécimal (jamais le jeton brut stocké en base).
  - `LoginRateLimiter` : fenêtre de tentatives échouées par e-mail normalisé (`maxFailedAttempts` = 5 → blocage temporaire `15 min`, réinitialisé sur succès).
  - `ActionTokenService` : émission de jeton `EMAIL_VERIFICATION` / `PASSWORD_RESET` (invalide les anciens jetons non consommés du même type pour l'utilisateur), consommation atomique à usage unique avec contrôle d'expiration.

### TS-03.3 — Sessions opaques, TOTP RFC 6238, codes de récupération et audit (US-03.4, US-03.5, US-03.6)
- **Statut :** ✅ Terminé
- **Dépôt / branche :** `myfamilybudget-domain-identity` (`multi_users`)
- **Commit prévu :** `feat(identity): implémente les sessions opaques, la MFA TOTP et l'audit de sécurité`
- **Composants (`identity-core`) :**
  - `SessionService` : création de session opaque (retourne le jeton brut une seule fois, stocke le hash SHA-256), validation avec contrôle `revokedAt == null`, expiration absolue et expiration d'inactivité (met à jour `lastActivityAt`), déconnexion, `revokeAllOtherSessions(userId, currentSessionId)`, `revokeAllSessions(userId)`.
  - `TotpService` (Java pur, RFC 6238, HMAC-SHA1, Base32 RFC 4648) : génération de secret 160 bits Base32, URI `otpauth://totp/...`, vérification à 6 chiffres avec tolérance ±1 fenêtre de 30 s en temps constant.
  - `MfaService` : génération des 8 codes de récupération (stockés hashés SHA-256), activation après vérification d'un premier code TOTP valide, validation TOTP ou code de récupération (usage unique), désactivation.
  - `SecurityAuditService` : enregistre chaque événement de sécurité sans jamais stocker de mot de passe, jeton ni secret SMTP.

### TS-03.4 — Entités JPA, adaptateurs et changelog Liquibase (US-03.2, US-03.4, US-03.5, US-03.6)
- **Statut :** ✅ Terminé
- **Dépôt / branche :** `myfamilybudget-domain-identity` (`multi_users`)
- **Commit prévu :** `feat(identity): ajoute la persistance JPA et Liquibase pour auth/session/MFA/audit`
- **Tables (préfixe `identity_`) :**
  - `identity_action_token`
  - `identity_user_session`
  - `identity_mfa_settings`
  - `identity_mfa_recovery_code`
  - `identity_security_audit_event`
- Ajout du `changeSet` `identity-core-3-auth-tables` dans `identity-core.changelog.xml`.

### TS-03.5 — Suite de tests de sécurité et installation locale (US-03.1 à US-03.6)
- **Statut :** ✅ Terminé
- **Dépôt / branche :** `myfamilybudget-domain-identity` (`multi_users`)
- **Commit prévu :** `test(identity): couvre Argon2id, tokens, sessions, TOTP et audit`
- **Tests unitaires :**
  - `Argon2PasswordHasherTest` (hash préfixé `{argon2}`, vérification positive/négative, détection `needsRehash` sur ancien préfixe).
  - `PasswordPolicyValidatorTest` (mots de passe acceptés/refusés).
  - `LoginRateLimiterTest` (verrouillage après 5 échecs, expiration du blocage, reset après succès).
  - `ActionTokenServiceTest` (usage unique, expiration, invalidation des anciens jetons).
  - `SessionServiceTest` (expiration inactivité 30 min, absolue 24 h, révocation autres sessions, révocation globale).
  - `TotpServiceTest` (vecteur officiel RFC 6238 + tolérance ±1 fenêtre + rejet hors fenêtre).
- **Vérification :** `mvn -o clean install` dans `myfamilybudget-domain-identity`.

## 4. Journal d'avancement

| Date | Événement | Dépôt / Commit |
|---|---|---|
| 2026-12-30 | Création du document de suivi et découpage d'EPIC-03 en 6 User Stories (US-03.1 à US-03.6). | `MyFamilyBudget` / `30840c70` |
| 2026-12-30 | Découpage des 6 User Stories en 5 Technical Stories (TS-03.1 à TS-03.5). | `MyFamilyBudget` / `89667d5e` |
| 2026-12-30 | TS-03.1 terminée : contrats, modèles, ports et exceptions `auth` dans `identity-api`. | `identity` / `90e18c7` |
| 2026-12-30 | TS-03.2 terminée : `Argon2PasswordHasher`, `PasswordPolicyValidator`, `OpaqueTokenService`, `LoginRateLimiter`, `ActionTokenService`. | `identity` / `bdb904c` |
| 2026-12-30 | TS-03.3 terminée : `SessionService`, `TotpService` (RFC 6238), `MfaService`, `SecurityAuditService`. | `identity` / `79420ab` |
| 2026-12-30 | TS-03.4 terminée : 5 entités JPA + `changeSet` Liquibase `identity-core-3-auth-tables`. | `identity` / `24404a3` |
| 2026-12-30 | TS-03.5 terminée : 17/17 tests verts dans `identity` (`mvn -o clean install` OK). Socle EPIC-03 clôturé (couplage web/Spring Security suivi en section 5). | `identity` / commit TS-03.5 |

## 5. Couplage restant à réaliser dans `MyFamilyBudget` (à ne pas oublier !)

> [!IMPORTANT]
> Ce couplage est volontairement tracé ici (Q1 = A) pour être réalisé dès que `myfamilybudget-domain-identity` est consommé par `back/bootstrap` (une fois `bank-connection:0.2.0-SNAPSHOT` résolu en local/CI).

- [ ] Ajouter `identity-api` et `identity-core` dans `MyFamilyBudget/back/bootstrap/pom.xml`.
- [ ] Ajouter `<include file="db/changelog/identity-core/identity-core.changelog.xml" relativeToChangelogFile="false"/>` dans `MyFamilyBudget/back/bootstrap/src/main/resources/db/changelog/db.changelog-master.xml`.
- [ ] Configurer Spring Security dans `back/web` / `back/bootstrap` :
  - Actif uniquement en mode `MULTI_USER` (`DeploymentMode.MULTI_USER`).
  - Cookie de session sécurisé (`HttpOnly`, `Secure` en HTTPS, `SameSite=Lax` ou `Strict`) + protection CSRF adaptée.
  - Endpoints REST : inscription, validation e-mail, renvoi validation, connexion (+ étape MFA si activée), déconnexion, reset mot de passe, révocation des autres sessions, activation/désactivation TOTP.
  - Raccordement d'envoi des liens (`validation e-mail`, `reset mot de passe`) vers `EmailOutboxPort` (`back/infra-mail`).
