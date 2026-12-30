# EPIC-06 — Service d'envoi d'e-mails (SMTP)

**Statut global :** ✅ Terminée (TS-06.1 à TS-06.5 implémentées, 12/12 tests `infra-mail` verts, installé en `.m2` local)
**Dépôt cible :** `MyFamilyBudget` (branche `multi_users`)
**Modules :** `back/application-api`, `back/infra-mail`, `back/bootstrap`, `back/myfamilybudget-bom`
**Exigences couvertes :** `MAIL-001` à `MAIL-005`
**Scope Conventional Commits :** `mail`
**Documents de référence :**
- [36-backlog-multi-utilisateurs-mfb.md](../36-backlog-multi-utilisateurs-mfb.md) (v4)
- [37-decoupage-epics-multi-utilisateurs.md](../37-decoupage-epics-multi-utilisateurs.md) (v3)

## 1. Décisions actées pour EPIC-06 (30/12/2026)

| # | Sujet | Décision retenue |
|---|---|---|
| Q1 | Emplacement du code SMTP | Nouveau module transverse `back/infra-mail` (patron identique à `back/infra-jpa`), port générique `EmailSenderPort` exposé dans `application-api` (respect strict du principe D1). |
| Q2 | SMTP absent / invalide en `MULTI_USER` | **Fail-fast au démarrage** si `MULTI_USER` et `mail.enabled=false` ou configuration SMTP absente/invalide/incohérente (hors profil `test`). Autorisé désactivé en `SINGLE_USER`. |
| Q3 | Résilience & file d'envoi (`MAIL-005`) | Outbox transactionnelle JPA/Liquibase (`mail_outbox`) + scheduler Spring de dépilement avec backoff exponentiel borné (5 tentatives max). Aucun appel réseau SMTP pendant la transaction métier. |
| Q4 | Tests d'intégration SMTP (`MAIL-004`) | Serveur SMTP de test local minimal en Java (`ServerSocket`) sans dépendance externe Gmail/Zimbra, vérifiant l'échange protocole réel bout-en-bout (`EHLO`, `MAIL FROM`, `RCPT TO`, `DATA`). |

## 2. User Stories

| ID | User Story | Exigences couvertes | Statut |
|---|---|---|---|
| **US-06.1** | En tant que développeur d'un silo, je veux disposer d'un port générique d'envoi d'e-mail (`EmailSenderPort` / `EmailMessage`) dans `application-api` pour demander un envoi sans dépendre d'un autre silo (principe D1). | `MAIL-001` | ✅ Terminée (TS-06.1) |
| **US-06.2** | En tant qu'exploitant, je veux configurer le serveur SMTP par environnement (`MYFAMILYBUDGET_MAIL_*` / `myfamilybudget.mail.*`), avec validation stricte au démarrage en `MULTI_USER` et rejet des combinaisons incohérentes (`SSL` + `STARTTLS` simultanés), sans jamais exposer les secrets. | `MAIL-001`, `MAIL-002`, `MAIL-003` | ✅ Terminée (TS-06.2) |
| **US-06.3** | En tant que système, je veux un adaptateur SMTP dans `back/infra-mail` utilisant Spring Mail / Jakarta Mail, traduisant proprement les erreurs techniques sans divulguer aucun secret. | `MAIL-001`, `MAIL-003` | ✅ Terminée (TS-06.2) |
| **US-06.4** | En tant qu'exploitant, je veux une file d'envoi résiliente (`mail_outbox`) avec dépôt transactionnel, dépilement planifié, retries avec backoff exponentiel borné (5 tentatives max) et statut observable. | `MAIL-005` | ✅ Terminée (TS-06.3) |
| **US-06.5** | En tant que développeur / exploitant, je veux un diagnostic SMTP non sensible (`Actuator` / `/actuator/info`), les variables documentées dans `.env.example` / Docker Compose, et un test d'intégration SMTP autonome. | `MAIL-003`, `MAIL-004` | ✅ Terminée (TS-06.4, TS-06.5) |

## 3. Technical Stories

### TS-06.1 — Port transverse `EmailSenderPort` dans `application-api` (US-06.1)
- **Statut :** ✅ Terminé
- **Commit prévu :** `feat(mail): ajoute le port EmailSenderPort dans application-api`
- **Fichiers à créer / modifier (`com.moe.myfamilybudget.application.port`) :**
  - `EmailMessage.java` : record (`String to`, `String subject`, `String bodyText`, `String idempotencyKey` nullable) avec validation stricte (`to`, `subject`, `bodyText` non vides).
  - `EmailSendException.java` : exception runtime générique (sans secret).
  - `EmailSenderPort.java` : interface (`void send(EmailMessage message)`).
  - `EmailOutboxPort.java` : interface (`UUID enqueue(EmailMessage message)` pour dépôt transactionnel non bloquant).
- **Contraintes :** `module-info.java` exporte déjà `com.moe.myfamilybudget.application.port` — aucune dépendance externe ajoutée.

### TS-06.2 — Module `back/infra-mail`, configuration SMTP, validation fail-fast et adaptateur (US-06.2, US-06.3)
- **Statut :** ✅ Terminé
- **Commit prévu :** `feat(mail): crée le module infra-mail avec configuration et adaptateur SMTP`
- **Fichiers à créer / modifier :**
  - `back/infra-mail/pom.xml` (hérite de `spring-boot-starter-parent` `3.4.2`, même patron que `infra-jpa`, dépend de `application-api`, `spring-boot-starter-mail`, `spring-boot-starter-data-jpa`, `spring-boot-starter-test`/`junit-jupiter` en test).
  - Déclaration `<module>infra-mail</module>` dans `back/pom.xml` et dans `back/myfamilybudget-bom/pom.xml`.
  - `MailProperties.java` (`@ConfigurationProperties(prefix = "myfamilybudget.mail")`) : `enabled`, `host`, `port` (défaut 587), `username`, `password`, `auth` (true), `starttls` (true), `ssl` (false), `from`, `fromName`, `maxAttempts` (5), `initialRetryDelay` (`PT1M`), `dispatchInterval` (`PT30S`). Méthode `validate(boolean multiUser)` :
    - Refuse `ssl && starttls` simultanés.
    - Si `enabled == true` : exige `host`, `port > 0`, `from`, et si `auth == true` exige `username` non vide.
    - Si `multiUser && !enabled` : lève `IllegalStateException` explicite.
    - `toString()` ne contient **jamais** `password`.
  - `MailConfiguration.java` : construit un `JavaMailSenderImpl` depuis `MailProperties` et expose `EmailSenderPort` (`SmtpEmailSenderAdapter`).
  - `SmtpEmailSenderAdapter.java` : implémente `EmailSenderPort`, envoie via `JavaMailSender`, encapsule toute erreur SMTP en `EmailSendException` avec message contrôlé sans secret.
  - `MailStartupValidator.java` (dans `back/bootstrap`) : valide `MailProperties` au démarrage (`MULTI_USER` hors profil `test` → fail-fast).

### TS-06.3 — Outbox transactionnelle `mail_outbox`, scheduler de reprise et Liquibase (US-06.4)
- **Statut :** ✅ Terminé
- **Commit prévu :** `feat(mail): ajoute l'outbox transactionnelle mail_outbox et son scheduler`
- **Fichiers à créer / modifier :**
  - `back/infra-mail/src/main/java/com/moe/myfamilybudget/infra/mail/outbox/` :
    - `MailOutboxStatus.java` : `PENDING`, `SENT`, `FAILED`.
    - `MailOutboxEntity.java` (`@Table(name = "mail_outbox")`, `@Id UUID id`, `recipient`, `subject`, `body_text`, `idempotency_key` nullable unique, `status`, `attempts`, `max_attempts`, `next_attempt_at`, `last_error`, `created_at`, `sent_at`).
    - `MailOutboxRepository.java` (Spring Data JPA).
    - `JpaEmailOutboxStore.java` (implémente `EmailOutboxPort`, idempotence sur `idempotencyKey`).
    - `MailOutboxDispatcher.java` : dépile les messages `PENDING` dus (`next_attempt_at <= now`), tente l'envoi via `EmailSenderPort` **hors** transaction métier, met à jour `SENT` ou replanifie avec backoff exponentiel borné (`initialRetryDelay * 2^(attempts-1)` plafonné à 6h), passe en `FAILED` après `maxAttempts`.
  - `back/infra-mail/src/main/resources/db/changelog/infra-mail/infra-mail.changelog.xml` : création de la table `mail_outbox` et index `(status, next_attempt_at)`.
  - Inclusion dans `back/bootstrap/src/main/resources/db/changelog/db.changelog-master.xml` + dépendance `infra-mail` dans `back/bootstrap/pom.xml`.

### TS-06.4 — Diagnostic Actuator non sensible, `application.yml`, `.env.example` et Docker Compose (US-06.5)
- **Statut :** ✅ Terminé
- **Commit prévu :** `chore(mail): expose le diagnostic SMTP et documente les variables d'environnement`
- **Fichiers à créer / modifier :**
  - `back/infra-mail/src/main/java/com/moe/myfamilybudget/infra/mail/MailInfoContributor.java` : ajoute dans `/actuator/info` uniquement `mail: { enabled, configured }` (zéro host, username, password).
  - `back/bootstrap/src/main/resources/application.yml` : bloc `myfamilybudget.mail.*` mappé sur `MYFAMILYBUDGET_MAIL_*`.
  - `back/bootstrap/src/test/resources/application.yml` : `myfamilybudget.mail.enabled: false`.
  - `.env.example`, `docker-compose.yml`, `docker-compose.prod.yml` : variables `MYFAMILYBUDGET_MAIL_*` documentées sans secret réel.

### TS-06.5 — Tests unitaires, outbox et intégration SMTP simulée (US-06.5)
- **Statut :** ✅ Terminé
- **Commit prévu :** `test(mail): valide la config SMTP, l'outbox et un serveur SMTP simulé`
- **Tests (`back/infra-mail/src/test/java`) :**
  - `MailPropertiesTest` : validation `ssl + starttls`, champs manquants, `MULTI_USER` sans mail, absence de `password` dans `toString()`.
  - `MailOutboxDispatcherTest` : succès → `SENT`, panne temporaire → retry avec backoff exponentiel, dépassement `maxAttempts` → `FAILED`.
  - `SmtpEmailSenderIntegrationTest` : démarre un faux serveur SMTP minimal (`ServerSocket` sur port libre), vérifie l'échange SMTP réel (`EHLO`, `MAIL FROM`, `RCPT TO`, `DATA`) via `SmtpEmailSenderAdapter`.

## 4. Journal d'avancement

| Date | Événement | Commit |
|---|---|---|
| 2026-12-30 | Création du document de suivi et découpage d'EPIC-06 en 5 User Stories (US-06.1 à US-06.5). | `18ab0af0` |
| 2026-12-30 | Découpage des 5 User Stories en 5 Technical Stories (TS-06.1 à TS-06.5). | `96a75e6f` |
| 2026-12-30 | TS-06.1 terminée : `EmailMessage`, `EmailSendException`, `EmailSenderPort`, `EmailOutboxPort` dans `application-api`. | `da4d8466` |
| 2026-12-30 | TS-06.2 terminée : module `back/infra-mail`, `MailProperties`, `MailConfiguration`, `SmtpEmailSenderAdapter`, `MailStartupValidator` et déclaration BOM/reactor/bootstrap. | commit TS-06.2 |
| 2026-12-30 | TS-06.3 terminée : `mail_outbox` (`MailOutboxEntity`, `JpaEmailOutboxStore`, `MailOutboxDispatcher`) et changelog Liquibase inclus dans `db.changelog-master.xml`. | commit TS-06.3 |
| 2026-12-30 | TS-06.4 terminée : `MailInfoContributor`, bloc `myfamilybudget.mail.*`, `.env.example` et Docker Compose. | `560cc536` |
| 2026-12-30 | TS-06.5 terminée : `MailPropertiesTest` (6/6), `MailOutboxDispatcherTest` (4/4), `SmtpEmailSenderIntegrationTest` (2/2) et `infra-mail` installé en `.m2`. EPIC-06 clôturée. | commit TS-06.5 |
