# 30 — Backlog : intégration de la connexion bancaire Enable Banking dans MyFamilyBudget

Statut : 🟢 Implémenté (EB-01 à EB-09) — prêt pour validation manuelle de bout en bout avec une vraie banque.

Convention d'identifiants : `EB-nn`.

## 1. Pourquoi ce document

Un POC indépendant (dépôt `myfamilybudget-domain-bank-connection`) a validé de bout en bout,
avec une IHM de test temporaire, qu'un utilisateur MyFamilyBudget (MFB) sans aucune connaissance
technique peut :

1. créer son propre compte développeur Enable Banking et sa propre application (email + clic sur
   un lien reçu, rien d'autre) ;
2. lier son compte bancaire (redirection vers sa banque, authentification forte, retour
   automatique) ;
3. obtenir ses transactions, sans jamais avoir à copier-coller un identifiant technique à la main.

Ce document découpe en patchs indépendants le travail restant : faire disparaître l'IHM de test du
POC et câbler ces mêmes capacités, par API, dans l'IHM définitive de MFB (section Settings).

## 2. Décisions actées (ne pas rouvrir sans en discuter)

- **`myfamilybudget-domain-bank-connection` reste le dépôt autonome, dédié, porteur de la
  capacité de connexion bancaire.** Pas de fusion avec `myfamilybudget-domain-bank-pointage` ni
  avec aucun autre silo.
- **Ce dépôt adopte la même architecture Maven que les autres silos** (voir référence exacte en
  4.1) : un pom parent (`domain-bank-connection`), un module `bank-connection-api` (contrats/ports,
  aucune dépendance Spring/JPA/OpenAPI, aucune dépendance vers un autre module du reactor) et un
  module `bank-connection-core` (implémentation, toujours sans Spring — le câblage Spring se fait
  exclusivement côté intégrateur, `MyFamilyBudget`).
- **Une seule application, un seul compte courant.** Pas de gestion multi-comptes ni
  multi-banques dans l'IHM visée par ce chantier : c'est une contrainte déjà posée pour
  l'application entière, pas une limite propre à cette fonctionnalité. D'éventuels travaux futurs
  sur le multi-comptes sont hors périmètre ici.
- **La synchronisation manuelle existante (vue Import) ne bouge pas** : elle reste disponible
  sans condition, quels que soient les réglages automatiques ci-dessous. C'est déjà le contrat
  `EnableBankingApi`/`EnableBankingApiServiceImpl` (`back/web`) utilisé par le bouton de la vue
  Import — aucun changement attendu sur ce chemin.
- **Le réglage du déclenchement automatique complète l'existant, il ne le remplace pas** (voir
  détail en 3.4/4.3) : la synchronisation périodique déjà en place continue d'exister, son
  intervalle devient réglable par l'utilisateur, et un déclenchement « au lancement de
  l'application » s'y ajoute en complément, indépendamment activable.
- **Ce réglage de synchronisation automatique n'implique à aucun moment
  `myfamilybudget-domain-bank-connection`** : il porte uniquement sur *quand* appeler
  `EnableBankingSyncService` (déjà dans `myfamilybudget-domain-bank-pointage`), pas sur la
  connexion elle-même. Sa donnée de configuration est une propriété du domaine Banque/Pointage,
  exposée par la façade Settings de `MyFamilyBudget` (voir `12-settings.md`) — il n'existe pas de
  dépôt « Settings » séparé, Settings est une façade REST portée par `MyFamilyBudget` lui-même.

## 3. Ce qui est déjà acquis (ne pas redémontrer)

- **Le flux de bout en bout fonctionne en local pur**, sans aucune adresse publique, grâce à une
  redirection en loopback (`https://localhost:<port>/callback`) — constaté en conditions réelles.
  Enable Banking exige néanmoins le schéma `https` même pour une adresse purement locale
  (certificat auto-signé généré au premier démarrage, voir `LocalTlsBootstrap` dans le POC).
- **Trois valeurs suffisent** à faire fonctionner la synchronisation bancaire côté MFB, et rien
  d'autre : `MYFAMILYBUDGET_ENABLE_BANKING_APPLICATION_ID`, `_PRIVATE_KEY_PATH`, `_ACCOUNTS` (format
  `"libellé 1|uid-1;libellé 2|uid-2;..."`). Voir `EnableBankingConfig` / `EnableBankingAccounts` /
  `EnableBankingClient` dans `myfamilybudget-domain-bank-pointage` (module `bank-pointage-core`).
  Le client de production appelle directement `GET /accounts/{uid}/balances` et
  `GET /accounts/{uid}/transactions` avec un JWT applicatif régénéré localement à chaque appel :
  **aucune notion de session à gérer au quotidien**, l'UID reste valable tant que le consentement
  sous-jacent (90 jours par défaut, voir `valid_until` dans `EnableBankingClient.startAuthorization`)
  n'a pas expiré.
- **L'UID d'un compte est scopé à la session qui l'a créée** : refaire le parcours de consentement
  (même pour le même compte bancaire) donne un nouvel UID, l'ancien devient invalide
  (`404 ACCOUNT_DOES_NOT_EXIST`). Une reconnexion complète doit donc toujours **remplacer** l'entrée
  existante dans `_ACCOUNTS`, jamais en ajouter une doublon.
- **Une application Enable Banking de production démarre "Inactive"** et doit être activée une
  fois en liant un vrai compte bancaire (`POST /auth` échoue sinon sur toute l'API, y compris la
  liste des banques). Cette activation initiale **se confond avec le premier consentement bancaire**
  de l'utilisateur : ce n'est pas une étape séparée à prévoir dans l'IHM MFB.
- **Le `.env` est désormais lu par MFB hors Docker** : `DotEnvLoader`
  (`back/bootstrap/.../config/DotEnvLoader.java`, appelé dans `ServerApplication.main` avant
  Spring) charge `./.env` — même répertoire que `./data` (voir `spring.datasource.url`) — pour la
  distribution portable (`MyFamilyBudget.bat`/`.sh`). Une variable d'environnement système déjà
  définie reste toujours prioritaire sur la même clé lue dans ce fichier.
- **Le POC sait déjà écrire cette configuration dans une installation MFB distante** (deux
  processus séparés, via `MyFamilyBudgetEnvWriter` et une variable `ENABLEBANKING_MFB_INSTALL_DIR`),
  validé en conditions réelles. **Ce mécanisme à deux processus ne sera plus nécessaire une fois
  intégré** : voir 4.3, simplification actée pour EB-06.

## 4. Cible technique

### 4.1 Squelette Maven de `myfamilybudget-domain-bank-connection` (EB-01)

Convention relevée telle quelle sur `myfamilybudget-domain-bank-pointage` (pom racine +
`bank-pointage-api` + `bank-pointage-core`), à reproduire à l'identique pour
`myfamilybudget-domain-bank-connection` :

| Élément | Référence (`bank-pointage`) | Cible (`bank-connection`) |
|---|---|---|
| `groupId` / `artifactId` racine | `com.moe.myfamilybudget` / `domain-bank-pointage` | `com.moe.myfamilybudget` / `domain-bank-connection` |
| Modules | `bank-pointage-api`, `bank-pointage-core` | `bank-connection-api`, `bank-connection-core` |
| Packaging racine | `pom`, `<modules>` | identique |
| Version | `${revision}` (CI Friendly Versions), résolu par `flatten-maven-plugin` (`resolveCiFriendliesOnly`, pas de modification du pom source) | identique |
| BOM | import de `com.moe.myfamilybudget:myfamilybudget-bom` en `dependencyManagement` | identique |
| Publication | `distributionManagement`/`repositories` vers `https://maven.pkg.github.com/bulldozer27350/myfamilybudget-domain-bank-pointage` | vers `.../myfamilybudget-domain-bank-connection` |
| Compatibilité binaire | `japicmp-maven-plugin` sur chaque module (`oldVersion` = `RELEASE`, `ignoreMissingOldVersion=true`) | identique |
| JPMS | `module-info.java` dans chaque module | identique |
| Contenu `*-api` | contrats/ports/modèles uniquement ; **aucune** dépendance Spring, JPA, OpenAPI, ni vers un autre module du reactor | contrats/ports/modèles pour l'onboarding et le consentement (voir EB-02/EB-03) |
| Contenu `*-core` | moteurs + intégration HTTP + persistance JPA ; **aucune dépendance Spring** (le module reste du Java pur, le câblage Spring est fait par l'intégrateur) | implémentation de l'onboarding/consentement (appels HTTP vers Enable Banking), toujours sans Spring |

Rappel du principe déjà en vigueur ailleurs dans le projet (confirmé en observant
`back/web/.../EnableBankingApiServiceImpl.java`) : les contrôleurs REST et tout le câblage Spring
vivent **exclusivement côté intégrateur** (`MyFamilyBudget`, module `back/web`), jamais dans un
dépôt `domain-*`. `EB-04` (ci-dessous) suit ce même pattern : un contrat OpenAPI côté `MyFamilyBudget`,
implémenté par une classe `*ServiceImpl` qui délègue à `bank-connection-core`.

### 4.2 Section Settings MFB et texte de réassurance (EB-04/EB-05)

Nouvelle section dans les Settings de MFB, par exemple **« Connexion bancaire »**, au même niveau
que les autres sections de `12-settings.md` (propriété métier côté
`myfamilybudget-domain-bank-pointage` pour tout ce qui concerne la synchronisation — voir 4.3 — et
côté `bank-connection` pour tout ce qui concerne la connexion elle-même, via les nouveaux
contrôleurs REST d'`EB-04`).

Parcours repris du POC, sans IHM de test intermédiaire : bouton « Connecter ma banque » → email +
clic sur le lien reçu (si aucune application n'existe encore, étape silencieuse, aucune information
technique montrée à l'utilisateur) → choix du pays puis de la banque → redirection vers la banque,
authentification forte, retour automatique → confirmation (nom de la banque, jamais l'UID
technique) → première synchronisation lancée immédiatement.

**Texte de réassurance**, sourcé, à intégrer tel quel (adaptation de forme possible, pas de fond) :

> MyFamilyBudget ne se connecte jamais directement à votre banque. Sous la réglementation
> européenne sur les services de paiement (DSP2, directive (UE) 2015/2366), seuls des prestataires
> agréés — les « AISP », Account Information Service Provider — ont le droit d'interroger une
> banque pour obtenir des informations de compte. MyFamilyBudget n'en est pas un et ne cherche pas
> à le devenir : la connexion passe par **Enable Banking Oy**, société finlandaise enregistrée comme
> AISP et supervisée par l'autorité de contrôle financier finlandaise (FIN-FSA)\* — un statut que
> chacun peut vérifier librement sur le registre public tenu par l'Autorité bancaire européenne\*\*,
> ou auprès de la FIN-FSA elle-même\*\*\*. Enable Banking est aujourd'hui connecté à plus de
> 2 700 banques dans une trentaine de pays européens\*\*\*\*.
>
> Vos identifiants bancaires ne transitent jamais par MyFamilyBudget : vous les saisissez
> uniquement sur le site de votre propre banque, au moment de l'authentification forte. Les clés
> techniques qui identifient votre installation de MyFamilyBudget auprès d'Enable Banking (un
> certificat et sa clé privée) sont générées sur votre ordinateur et y restent : seule la partie
> publique de ce certificat est transmise à Enable Banking, jamais la clé privée. Concrètement,
> personne d'autre que votre propre installation de MyFamilyBudget ne peut se faire passer pour
> elle.
>
> Selon les conditions d'utilisation officielles d'Enable Banking, les données de votre compte
> transitent par leur service mais n'y sont pas enregistrées†. Ce n'est d'ailleurs pas qu'une
> promesse commerciale : l'article 67 de la directive DSP2 interdit explicitement à un AISP
> d'utiliser, de consulter ou de conserver des données à toute autre fin que la prestation du
> service d'information sur les comptes explicitement demandée par l'utilisateur††. Les
> transactions que vous récupérez ne sont conservées, en clair, que localement par votre propre
> installation de MyFamilyBudget — exactement comme n'importe quel autre moyen d'import déjà
> disponible dans l'application.

Notes et sources (à conserver comme annotations dans le patch qui intègre ce texte, pour qu'un
futur agent puisse les retrouver) :

- \* Conditions d'utilisation officielles d'Enable Banking : <https://tilisy.enablebanking.com/terms>
  (« registered service provider — Account Information Service Provider, AISP — and supervised by
  the Finnish Financial Supervisory Authority »). Enable Banking Oy, Otakaari 5, 02150 Espoo,
  Finlande.
- \*\* Registre centralisé des établissements de paiement de l'Autorité bancaire européenne (EBA),
  prévu par l'article 15 de la directive DSP2 : <https://www.eba.europa.eu/risk-and-data-analysis/data/registers/payment-institutions-register>
- \*\*\* Autorité de contrôle financier finlandaise (FIN-FSA / Finanssivalvonta), page dédiée aux
  prestataires de services de paiement : <https://www.finanssivalvonta.fi/en/banks/authorisations-registrations-and-notifications/payment-service-providers/>
- \*\*\*\* Chiffre communiqué par Enable Banking elle-même (description publique du service) ; à
  revérifier/rafraîchir avant publication, ce type de chiffre évolue.
- † Conditions d'utilisation officielles d'Enable Banking, même source que \* : « Your payment
  account data flows through Enable Banking API and won't be registered there. »
- †† Directive (UE) 2015/2366 (DSP2), article 67, paragraphe 2, point f) — texte consolidé :
  <https://www.legislation.gov.uk/eudr/2015/2366/article/67/adopted> (reprend l'article tel
  qu'adopté ; pour la version officiellement en vigueur, se référer à EUR-Lex).

Point de vigilance pour l'agent qui intègre ce texte : seul le chiffre marqué \*\*\*\* est à
revérifier avant publication (il peut dater). Le reste (statut réglementaire, non-enregistrement
des données, article 67) s'appuie sur des sources primaires (texte de loi, conditions d'Enable
Banking elle-même) et n'a pas besoin d'être revérifié à chaque patch — seulement si l'une de ces
sources change de contenu de façon substantielle.

### 4.3 Réglage de synchronisation automatique (EB-07)

Modèle retenu, trois leviers indépendants (jamais un choix exclusif) :

1. **Manuelle** (bouton de la vue Import) — existant, inchangé, toujours disponible.
2. **Au lancement de l'application** — nouveau booléen : si activé, une synchronisation est
   déclenchée une fois, juste après le démarrage complet de MFB.
3. **Périodique, intervalle réglable** — reprise de l'existant
   (`EnableBankingSyncScheduler`, `back/server/internal/enablebanking`, aujourd'hui
   `@Scheduled(fixedDelayString = "${myfamilybudget.enable-banking.refresh.interval:PT6H}")`) :
   l'intervalle, aujourd'hui figé au déploiement, devient un réglage utilisateur (activable/
   désactivable, valeur en heures modifiable), au lieu d'une propriété technique fixe.

Répartition :

- **`myfamilybudget-domain-bank-pointage`** (`bank-pointage-api`/`bank-pointage-core`) : porte le
  modèle/port/persistance de ces deux réglages (booléen « au lancement », booléen + valeur
  « périodique »), au même titre que les autres paramètres déjà possédés par ce domaine.
- **`MyFamilyBudget`** : la façade Settings expose la lecture/écriture de ces deux réglages (même
  mécanique que le reste de `12-settings.md`) ; `EnableBankingSyncScheduler` (`back/server`) lit
  désormais l'intervalle depuis ce réglage persisté au lieu d'une propriété Spring statique, et
  gagne un déclenchement supplémentaire sur `ApplicationReadyEvent` quand le réglage « au
  lancement » est actif (un seul passage, pas de répétition).
- **`myfamilybudget-domain-bank-connection` n'intervient à aucun moment ici** (voir décision en
  section 2) : ce dépôt ignore tout de la planification, il ne fait qu'exposer la capacité de se
  connecter à une banque.

### 4.4 Reconfiguration sans redémarrage (EB-06)

Le POC a dû résoudre ce problème en faisant communiquer **deux processus Java séparés** (le POC
et MyFamilyBudget), d'où le détour par un fichier `.env` réécrit sur disque et un répertoire
d'installation à indiquer (`ENABLEBANKING_MFB_INSTALL_DIR`). **Une fois `bank-connection-core`
intégré comme dépendance directe de `MyFamilyBudget` (même JVM, même processus), ce détour
disparaît** : il n'y a plus qu'une reconfiguration en mémoire à faire, par un simple appel de
méthode, sans aucun réseau ni fichier à faire transiter entre deux applications.

Cible retenue pour EB-06 :

1. `EnableBankingConfig` (`bank-pointage-core`) gagne une méthode de reconfiguration (état interne
   rendu mutable de façon sûre, y compris si une synchronisation est en cours) — remplace la
   construction actuelle figée au démarrage (`@Bean(initMethod = "init")`).
2. À l'issue d'un consentement bancaire réussi (contrôleur `back/web` d'`EB-04`), MyFamilyBudget :
   - appelle directement cette reconfiguration (effet immédiat, sans redémarrage) ;
   - écrit, dans son **propre** répertoire d'installation (celui du processus en cours — trivial à
     connaître, plus besoin d'un chemin à configurer) : `.env` (mise à jour en place des 3
     variables, sans toucher au reste du fichier — reprise de la logique déjà validée dans
     `MyFamilyBudgetEnvWriter`) et `secrets/enable-banking/private_key.pem`.
3. Au redémarrage naturel du poste, `DotEnvLoader` relit ce `.env` à jour comme à n'importe quel
   démarrage normal : les deux canaux (mémoire, disque) convergent sans synchronisation
   particulière à prévoir entre eux.

Aucun endpoint HTTP interne, aucune restriction d'accès réseau à mettre en place : c'était
nécessaire uniquement pour faire parler deux processus séparés, ce qui ne sera plus le cas.

### 4.5 Renouvellement du consentement en un clic (EB-09)

Le décompte des jours restants (EB-08) montrait déjà l'échéance, mais renouveler le consentement
obligeait à retraverser la sélection manuelle du pays puis de la banque (étape 3/3 du parcours de
connexion), alors qu'il s'agit quasi systématiquement de reconduire la **même** banque. Objectif :
dépendre le moins possible du site Enable Banking lui-même, et gérer le maximum depuis l'IHM MFB —
sans jamais contourner l'authentification forte sur le site de la banque, seule étape que la
réglementation DSP2 impose de garder hors de MyFamilyBudget.

Cible retenue :

- `myfamilybudget-domain-bank-connection` conserve, en plus des comptes déjà connectés, la dernière
  banque (`aspspName`/`aspspCountry`) avec laquelle un consentement a été mené à bien (nouveau
  fichier local `last-aspsp.json`, même répertoire que les autres fichiers d'onboarding) ; exposée
  par `BankConsentService#getLastAspsp()`.
- `startBankConnectionConsent` (`back/web`) accepte un corps de requête sans `aspspName` : dans ce
  cas, il reprend directement la dernière banque connue au lieu de répondre une erreur de
  validation. Le parcours de sélection manuelle (étape 3/3) reste disponible tel quel pour changer
  de banque.
- Section Settings : un bouton « Renouveler le consentement (<nom de la banque>) » apparaît dès
  qu'une banque a déjà été connectée avec succès, juste sous le décompte des jours restants (teinté
  en rouge dès qu'il reste 7 jours ou moins, ou que le consentement a expiré) ; il relance le même
  flux DSP2 que la connexion initiale (redirection vers la banque, authentification forte), sans
  jamais faire reparcourir la liste des ~2 700 banques Enable Banking pour une simple reconduction.
- Le décompte lui-même gagne une barre de progression visuelle (jours restants rapportés aux 90
  jours de validité), pour un repère immédiat sans calcul mental à partir de `consentExpiresAt`.

## 5. Backlog

| ID | Patch | Dépôt | Dépend de | Bloque | Statut |
|---|---|---|---|---|---|
| EB-01 | Squelette Maven (pom parent, `bank-connection-api`, `bank-connection-core`) — voir 4.1 | `myfamilybudget-domain-bank-connection` | — | EB-02 | 🟢 Fait |
| EB-02 | Migrer l'onboarding (email, lien, création d'application) vers `bank-connection-core`/`bank-connection-api`, retrait de l'IHM de test | `myfamilybudget-domain-bank-connection` | EB-01 | EB-03 | 🟢 Fait |
| EB-03 | Migrer le flux de consentement bancaire (liste des banques, démarrage, callback, extraction des comptes) | `myfamilybudget-domain-bank-connection` | EB-02 | EB-04 | 🟢 Fait |
| EB-04 | Nouveaux endpoints REST (`back/web`), contrat OpenAPI dédié, implémentation façon `EnableBankingApiServiceImpl`, délégation à `bank-connection-core` | `MyFamilyBudget` | EB-03 | EB-05, EB-06 | 🟢 Fait |
| EB-05 | Nouvelle section Settings frontend (`view/`) : texte de réassurance (4.2), parcours de connexion, état de la connexion | `MyFamilyBudget` | EB-04 | — | 🟢 Fait |
| EB-06 | Reconfiguration à chaud de `EnableBankingConfig` + écriture `.env`/secrets dans l'installation courante (voir 4.4) | `myfamilybudget-domain-bank-pointage` + `MyFamilyBudget` | EB-04 | — | 🟢 Fait |
| EB-07 | Réglage de synchronisation (au lancement + périodique réglable), en complément du manuel existant — voir 4.3 | `myfamilybudget-domain-bank-pointage` + `MyFamilyBudget` | — | — | 🟢 Fait |
| EB-08 | Détection explicite de l'expiration du consentement (90 jours) côté `EnableBankingClient`, + notification avant échéance | `myfamilybudget-domain-bank-pointage` (+ `myfamilybudget-domain-notifications`) | — | — | 🟢 Fait |
| EB-09 | Renouvellement du consentement en un clic (dernière banque mémorisée, bouton dédié, barre de progression du décompte) — voir 4.5 | `myfamilybudget-domain-bank-connection` + `MyFamilyBudget` | EB-08 | — | 🟢 Fait |

EB-07 et EB-08 sont indépendants du reste et peuvent être traités en parallèle de EB-01 à EB-06.
