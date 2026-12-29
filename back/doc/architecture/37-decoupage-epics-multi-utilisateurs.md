# 37 --- Découpage en Epics : chantier multi-utilisateurs MFB

**Version :** 3 --- 29 décembre 2026\
**Statut :** proposition de découpage de granularité grosse (niveau
Epic), à partir du backlog fonctionnel [36-backlog-multi-utilisateurs-mfb.md](36-backlog-multi-utilisateurs-mfb.md)
(v4) et de l'inspection réelle des 12 dépôts GitHub du projet.

**Décisions actées le 29/12/2026** :
- **EPIC-00** : nouveau dépôt satellite `myfamilybudget-domain-identity`,
  suivant le même patron `*-api`/`*-core` que les autres domaines.
- **EPIC-06** : capacité SMTP transverse dans `MyFamilyBudget` (et non
  une extension du domaine `notifications`), pour respecter le principe
  D1 (aucune dépendance directe entre dépôts satellites) --- le nouveau
  dépôt `identity` n'aurait sinon aucun moyen propre d'envoyer un e-mail
  sans dépendre du dépôt `notifications`.
- **Statut de `myfamilybudget-domain-market`** : données partagées de
  référence, hors périmètre de l'isolation par Workspace (pas de
  `workspace_id`, politique explicite « table partagée » au sens de
  DATA-001).

## 0. Méthode et constat préalable

Ce document ne contient pas encore de patchs ni de user stories. Il
découpe le travail du backlog 36 en **Epics** --- des blocs de travail
cohérents, assez gros pour être négociés et priorisés, mais pas encore
découpés en tickets d'implémentation. Le redécoupage fin (Epic → user
stories → technical stories) interviendra dans un second temps, juste
avant le démarrage de chaque Epic.

**Constat issu de l'inspection des dépôts** (clonage superficiel du
29/12/2026) :

- `MyFamilyBudget` est le dépôt hôte : il porte le monolithe exécutable
  (`back/bootstrap`), la couche web (`back/web`), l'orchestration
  applicative (`back/application`, `back/application-api`), la
  persistance JPA transverse (`back/infra-jpa`), le BOM Maven, ainsi que
  toute la configuration de déploiement (Docker, k8s, `.env.example`).
- Les 11 autres dépôts (`myfamilybudget-domain-*`) suivent tous le même
  patron de silo : un module `*-api` (contrats purs, sans framework) et
  un module `*-core` (implémentation), chacun propriétaire de ses
  entités et migrations, sans dépendance entre silos (principe `D1` du
  dépôt principal, voir `back/doc/architecture/00-principes.md`).
- **Aucun des 12 dépôts ne porte aujourd'hui de notion d'identité, de
  compte, de Workspace ou de session.** Le sujet multi-utilisateurs est
  entièrement neuf : il n'y a pas de dépôt `myfamilybudget-domain-identity`
  dans la liste fournie. Ce point est tranché par EPIC-00 ci-dessous.
- Le dépôt `myfamilybudget-domain-notifications` porte déjà un
  `NotificationDispatchService` avec une notion de canaux d'envoi, mais
  strictement pour les règles métier de notification budgétaire
  (seuils, objectifs...). Il ne porte pas de service SMTP générique
  aujourd'hui.
- `myfamilybudget-domain-market` porte des données de référence (cours de
  marché) partagées, hors isolation par Workspace (décision du
  29/12/2026).

## 1. Liste des Epics

### EPIC-00 --- Décision d'architecture : où vit l'identité multi-utilisateurs ? ✅ tranché (29/12/2026)

- **Dépôt cible :** nouveau dépôt satellite **`myfamilybudget-domain-identity`**,
  suivant le même patron `identity-api` / `identity-core` que les autres
  domaines (cf. `27-strategie-multi-depots-bom-semver.md`).
- **Couvre :** principes de la section 2 du backlog 36, prérequis à
  ID-*, AUTH-*, SESS-*, INV-*, DEL-*
- **Contenu :** créer le dépôt (structure Maven, `cliff.toml`,
  `CONTRIBUTING.md`, `release-note.md`, doc `irs.adoc`/`srs.adoc` comme
  les autres silos), l'ajouter au BOM (`myfamilybudget-bom`) et aux
  dépendances de `back/bootstrap` dans `MyFamilyBudget`.
- **Conséquence directe** : comme `identity` est désormais un dépôt
  satellite au même titre que `notifications`, le principe D1 (« aucun
  silo ne connaît un autre silo ») s'applique pleinement entre les deux
  --- ce qui a tranché EPIC-06 (voir ci-dessous).

### EPIC-01 --- Configuration de déploiement et secrets

- **Dépôt cible :** `MyFamilyBudget` (`back/bootstrap`, `Dockerfile`,
  `docker-compose*.yml`, `k8s/`, `.env.example`)
- **Couvre :** DEP-001 à DEP-004, CFG-001, CFG-002
- **Contenu :** propriété `mfb.deployment.mode` (SINGLE_USER /
  MULTI_USER), lecture par variable d'environnement, garde-fou au
  démarrage sur valeur absente/inconnue, exposition du mode dans les
  diagnostics (actuator), séparation `.env` / gestionnaire de secrets.
- **Dépendances :** aucune ; peut démarrer en parallèle du reste.

### EPIC-02 --- Fondations identité, comptes et Workspaces

- **Dépôt cible :** `myfamilybudget-domain-identity`
- **Couvre :** ID-001 à ID-005
- **Contenu :** entités Utilisateur, Workspace, association
  utilisateur/Workspace, contraintes d'unicité, règle « un compte, un
  Workspace ».
- **Dépendances :** EPIC-00.

### EPIC-03 --- Authentification et sécurité du compte

- **Dépôt cible :** `myfamilybudget-domain-identity`, + `back/web` (filtres
  Spring Security, endpoints REST) côté `MyFamilyBudget`
- **Couvre :** AUTH-001 à AUTH-005
- **Contenu :** connexion e-mail/mot de passe, hash, politique de mot de
  passe, validation d'adresse e-mail, gestion des sessions, MFA (TOTP),
  révocation et audit de sécurité.
- **Dépendances :** EPIC-02, EPIC-06 (envoi des e-mails de validation).

### EPIC-04 --- Sessions exclusives par Workspace

- **Dépôt cible :** `myfamilybudget-domain-identity`, + `back/infra-jpa` pour
  le verrouillage optimiste transverse
- **Couvre :** SESS-001, SESS-002
- **Contenu :** unicité de la session active par Workspace, remplacement
  avec confirmation, cohérence avec le verrouillage optimiste déjà en
  place sur les entités sensibles.
- **Dépendances :** EPIC-02, EPIC-03.

### EPIC-05 --- Invitations

- **Dépôt cible :** `myfamilybudget-domain-identity`
- **Couvre :** INV-001 à INV-003 (y compris la limite de 2
  invitations/jour actée le 29/12/2026)
- **Contenu :** création, acceptation, suivi et révocation des
  invitations.
- **Dépendances :** EPIC-02, EPIC-06.

### EPIC-06 --- Service d'envoi d'e-mails (SMTP) ✅ tranché (29/12/2026)

- **Dépôt cible :** capacité technique transverse dans `MyFamilyBudget`
  (ex. module `back/infra-mail`), **et non** une extension du domaine
  métier `myfamilybudget-domain-notifications`. Justification : depuis
  qu'`identity` est un dépôt satellite (EPIC-00), loger le SMTP dans
  `notifications` obligerait `identity` à en dépendre directement, ce
  qui violerait le principe D1. Le port d'envoi générique (« envoyer un
  e-mail ») est exposé côté `MyFamilyBudget` et consommé par
  l'orchestration applicative (`back/application`) pour le compte des
  deux silos (`identity`, `notifications`), jamais par une dépendance
  directe entre silos.
- **Précision :** chaque silo exprime son besoin par un port de son module
  `*-api` (ou par un résultat traité par `back/application`) ; l'adaptateur
  est fourni par `MyFamilyBudget`. Pour `notifications`, le contrat
  `NotificationChannel` existant permet d'ajouter un canal e-mail.
- **Couvre :** MAIL-001 à MAIL-005
- **Contenu :** configuration SMTP par environnement, variables
  dédiées, comportement si SMTP absent/indisponible, tests de connexion,
  file d'envoi résiliente (outbox).
- **Dépendances :** EPIC-00, EPIC-01 (configuration).

### EPIC-07 --- Suppression, départ et cycle de vie des comptes/Workspaces

- **Dépôt cible :** `myfamilybudget-domain-identity` (+ EPIC-06 pour les
  e-mails d'information)
- **Couvre :** DEL-001 à DEL-004, LIFE-001, LIFE-002
- **Contenu :** suppression de Workspace avec délai de grâce,
  suppression de compte, départ d'un Workspace partagé, rappels
  d'inactivité, gestion des adresses non joignables.
- **Dépendances :** EPIC-02, EPIC-06.

### EPIC-08 --- Isolation des données multi-Workspace (RLS)

- **Dépôt cible :** transverse --- mécanisme central dans
  `MyFamilyBudget/back/infra-jpa` (abstraction `WorkspaceContext`, GUC
  `app.workspace_id`), puis déclinaison **dépôt par dépôt** : `credit`,
  `notifications`, `treasury`, `bank-pointage`, `wealth`, `tax`,
  `retirement`, `analysis`, `goals`, `settings` (ajout de `workspace_id`,
  politiques RLS, migrations Liquibase locales à chaque silo,
  conformément à DATA-004). `market` est exclu : ses données sont des
  références partagées (décision du 29/12/2026), traitées par une
  politique explicite « table partagée », sans `workspace_id`.
- **Couvre :** DATA-001 à DATA-004
- **Contenu :** mécanisme central d'abord, puis un sous-Epic par dépôt
  domaine -- ce qui permet de paralléliser une fois le mécanisme central
  posé, et de commencer par les domaines les plus simples (ex.
  `settings`, `goals`) avant les plus complexes (`treasury`,
  `bank-pointage`, `wealth`).
- **Dépendances :** EPIC-02 (Workspace existe), EPIC-00.

### EPIC-09 --- Import / export entre déploiements

- **Dépôt cible :** transverse --- orchestration dans
  `MyFamilyBudget/back/application`, port export/import propre à chaque
  silo (même liste de dépôts qu'EPIC-08).
- **Couvre :** MIG-001 à MIG-003
- **Contenu :** export JSON par Workspace, import validé dans un
  Workspace cible. Rappel du principe acté le 29/12/2026 : les
  identifiants du JSON ne servent qu'à naviguer les relations au sein du
  document, jamais à être réinjectés comme clés techniques en base.
- **Dépendances :** EPIC-08 doit être posé (au moins le mécanisme
  central) avant de spécifier l'export/import par silo.

### EPIC-10 --- Tests, sécurité et exploitation transverses

- **Dépôt cible :** principalement `MyFamilyBudget` (`tests/gate`,
  Testcontainers PostgreSQL, observabilité), avec extension des suites
  de tests existantes de chaque dépôt domaine concerné par EPIC-08.
- **Couvre :** TEST-001 à TEST-004, OPS-001, OPS-002
- **Contenu :** tests d'isolation multi-Workspace, tests de sessions et
  d'invitations, tests SMTP, tests de configuration de déploiement,
  sauvegarde/restauration, observabilité.
- **Dépendances :** transverse, se construit au fil de l'avancement des
  autres Epics plutôt qu'à la fin.

## 2. Ordre de dépendance recommandé

```
EPIC-00 (décision d'archi) ──┬─→ EPIC-02 ─┬─→ EPIC-03 ─→ EPIC-04
                              │            ├─→ EPIC-05
                              │            └─→ EPIC-07
                              └─→ EPIC-06 ──┘ (envoi d'e-mails, requis par 03/05/07)

EPIC-01 (config) ── indépendant, peut démarrer immédiatement

EPIC-00 ──→ EPIC-08 (mécanisme central) ──→ EPIC-08 par dépôt (parallélisable)
                                        └──→ EPIC-09 (import/export, dépôt par dépôt)

EPIC-10 ── transverse, en continu dès que EPIC-02/08 existent
```

## 3. Points tranchés et points ouverts

Tranchés le 29/12/2026 :

1. EPIC-00 : nouveau dépôt satellite `myfamilybudget-domain-identity`.
2. EPIC-06 : capacité SMTP transverse dans `MyFamilyBudget`.
3. `myfamilybudget-domain-market` : données partagées, sans
   `workspace_id`.

Reste ouvert :

- Ordre de priorité entre EPIC-08/EPIC-09 par dépôt (quel silo migrer en
  premier), à fixer au moment du redécoupage fin selon la complexité réelle
  de chaque domaine.

## 4. Convention de commit pour la suite

Le redécoupage fin (user stories / technical stories) produira des
patchs par dépôt. Chaque dépôt suit déjà Conventional Commits (cf.
`CONTRIBUTING.md` de `MyFamilyBudget`, repris par les dépôts satellites).
Suggestion de portée (`scope`) par Epic, à ajuster au redécoupage
fin :

| Epic | Scope indicatif |
|---|---|
| EPIC-01 | `deploy`, `config` |
| EPIC-02 à EPIC-05, EPIC-07 | `identity` |
| EPIC-06 | `mail` |
| EPIC-08 | `workspace` dans chaque dépôt concerné |
| EPIC-09 | `migration` ou `import-export` |
| EPIC-10 | `test`, `ops` |
