# EPIC-06 — Service d'envoi d'e-mails (SMTP)

**Statut global :** 🟡 En cours de cadrage (User Stories validées)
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
| **US-06.1** | En tant que développeur d'un silo, je veux disposer d'un port générique d'envoi d'e-mail (`EmailSenderPort` / `EmailMessage`) dans `application-api` pour demander un envoi sans dépendre d'un autre silo (principe D1). | `MAIL-001` | ⚪ À découper |
| **US-06.2** | En tant qu'exploitant, je veux configurer le serveur SMTP par environnement (`MYFAMILYBUDGET_MAIL_*` / `myfamilybudget.mail.*`), avec validation stricte au démarrage en `MULTI_USER` et rejet des combinaisons incohérentes (`SSL` + `STARTTLS` simultanés), sans jamais exposer les secrets. | `MAIL-001`, `MAIL-002`, `MAIL-003` | ⚪ À découper |
| **US-06.3** | En tant que système, je veux un adaptateur SMTP dans `back/infra-mail` utilisant Spring Mail / Jakarta Mail, traduisant proprement les erreurs techniques sans divulguer aucun secret. | `MAIL-001`, `MAIL-003` | ⚪ À découper |
| **US-06.4** | En tant qu'exploitant, je veux une file d'envoi résiliente (`mail_outbox`) avec dépôt transactionnel, dépilement planifié, retries avec backoff exponentiel borné (5 tentatives max) et statut observable. | `MAIL-005` | ⚪ À découper |
| **US-06.5** | En tant que développeur / exploitant, je veux un diagnostic SMTP non sensible (`Actuator` / `/actuator/info`), les variables documentées dans `.env.example` / Docker Compose, et un test d'intégration SMTP autonome. | `MAIL-003`, `MAIL-004` | ⚪ À découper |

## 3. Journal d'avancement

| Date | Événement | Commit |
|---|---|---|
| 2026-12-30 | Création du document de suivi et découpage d'EPIC-06 en 5 User Stories (US-06.1 à US-06.5). | *(à venir)* |
