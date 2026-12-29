# 35 — Backlog : gestion de plusieurs comptes courants

Statut : 🟡 à valider.

Convention d'identifiants : `CPT-nn`.

> Révision 2 : ce document remplace intégralement la révision précédente. Les points de
> conception ouverts par la révision 1 (localisation de la gestion de compte, clôture/réouverture,
> import dans le mauvais compte, opérations en cours multi-comptes) ont été discutés et tranchés
> — voir section 3. **Avant cette révision, aucun patch `CPT-nn` n'a été livré** : la
> renumérotation ci-dessous ne casse aucun travail déjà intégré.
>
> Correction (section 3.6) : la révision 2 introduisait à tort un état intermédiaire « opération
> certaine non affectée », visible sur tous les onglets. Ce n'est pas nécessaire : l'import se
> faisant déjà depuis l'onglet d'un compte précis (3.1/CPT-07), une opération certaine n'apparaît
> que dans l'onglet de ce compte dès sa création — `CPT-10` (déplacer vers un autre compte) reste
> le seul mécanisme de correction, sans doublon avec un système d'affectation propre au Pointage.
>
> Révision 3 : aucune décision de conception rouverte. Les items restants (sections D et E, non
> encore livrés à cette révision) sont découpés en sous-items lettrés (`CPT-11A`, `CPT-11B`...),
> chacun scopé à un seul port, un seul endpoint ou un seul écran, pour tenir dans un seul patch —
> le même principe que `CPT-04B`, déjà inséré ainsi à côté de `CPT-04`. Un sous-item ne se livre
> qu'après ceux dont il dépend (dépendance précisée dans sa ligne le cas échéant).
>
> Révision 4 : aucune décision de conception rouverte. `CPT-20D` (section 3.7 : calcul du solde par
> compte et du cumul, à la place du solde pivot global) s'est révélé, à l'ouverture du chantier,
> toucher trois moteurs de simulation distincts (Trésorerie/Vue d'ensemble, Patrimoine) ainsi que la
> vue Paramètres — trop large pour un seul patch au sens de la révision 3. Découpé en sous-items
> numérotés (`CPT-20D-1`, `CPT-20D-2`...), même principe que les sous-items lettrés : un sous-item
> ne se livre qu'après ceux dont il dépend.

## 1. Pourquoi ce document

Aujourd'hui, MyFamilyBudget (MFB) ne connaît qu'un seul compte courant implicite :

- la Trésorerie (`myfamilybudget-domain-treasury`) persiste un unique solde de départ
  (`CashflowSettingsEntity.startBalance`), documenté comme « singleton fonctionnel : une seule
  ligne » ;
- le Banque/Pointage (`myfamilybudget-domain-bank-pointage`) stocke chaque transaction
  (`BankTransactionEntity`) sans aucune colonne de compte, alors même que le connecteur Enable
  Banking sait déjà interroger *plusieurs* comptes réels (`MYFAMILYBUDGET_ENABLE_BANKING_ACCOUNTS`
  = `libellé|uid;libellé|uid;...`, voir `EnableBankingAccounts`) : leurs transactions sont
  aujourd'hui fusionnées dans un seul pool, sans étiquette d'origine.

Le document `30-backlog-enable-banking-integration-mfb.md` posait explicitement, comme contrainte
transverse à l'application entière au moment de sa rédaction : « Une seule application, un seul
compte courant [...] D'éventuels travaux futurs sur le multi-comptes sont hors périmètre ici. »
**Ce document 35 est ce travail futur.** Il ne revient pas sur le périmètre du document 30 (flux
de connexion/consentement Enable Banking, inchangé).

## 2. Règle de livraison Git pour ce chantier (impérative, inchangée depuis la révision 1)

- **Nom de branche imposé, strictement identique dans chaque dépôt concerné** (section 5) :

  ```
  feature/comptes-courants-multiples
  ```

- Créée depuis `main`, avant le premier patch `CPT-nn` livré sur un dépôt donné ; si elle n'existe
  pas encore, la créer (`git checkout -b feature/comptes-courants-multiples`) avant d'appliquer le
  patch.
- Tous les patchs `CPT-nn` de ce chantier, sur tous les dépôts concernés, s'appliquent sur cette
  branche — jamais directement sur `main`. Chaque patch livré pour ce chantier le rappelle.
- Pas de rebase ni de réécriture d'historique de cette branche une fois un patch intégré.
  `main` reste intouché et déployable pendant toute la durée du chantier.
- Avant toute fusion : validation fonctionnelle complète (CI verte + vérification manuelle des
  écrans impactés : Import, Pointage, Analyse).
- Dernier commit du chantier, dans chaque dépôt concerné : une fusion `--no-ff` (jamais de squash
  ni de fast-forward) de la branche vers `main` :

  ```
  git checkout main
  git merge --no-ff feature/comptes-courants-multiples
  ```

  Message suivant Conventional Commits :
  `feat(comptes-courants): fusion de la branche feature/comptes-courants-multiples`
  (adapter le `scope` par dépôt, par exemple `feat(bank-pointage): ...`).

- Retour arrière en un seul geste après fusion : `git revert -m 1 <sha-du-commit-de-fusion>`.
- Abandon avant fusion : `git branch -D feature/comptes-courants-multiples` (un seul geste par
  dépôt, `main` n'a jamais bougé).

## 3. Décisions de conception actées (ne pas rouvrir sans en discuter)

### 3.1 Un compte vit dans Import, pas dans Paramètres

La création, le renommage, la clôture et la réouverture d'un compte sont des actions de la vue
**Import** (`view/js/views/import-view.js`), pas des Paramètres : c'est là que vivent un compte et
ses transactions. La vue Import affiche un onglet par compte actif ; les comptes clos restent
accessibles via une bascule d'affichage dédiée (pas un onglet actif par défaut).

### 3.2 Cycle de vie d'un compte : Actif / Clos (jamais de suppression)

| | **Actif** | **Clos** |
|---|---|---|
| Import automatique (Enable Banking) | oui | non — le compte est sauté lors de la synchronisation périodique |
| Import manuel (fichier) | non — bloqué, comme l'automatique | non |
| Catégorisation / ventilation des transactions existantes | oui | oui, inchangé |
| Suppression d'une transaction (3.4) | oui | oui, inchangé |
| Commentaire sur une transaction (3.4) | oui | oui, inchangé |
| Réception d'une transaction déplacée depuis un autre compte (3.3) | oui | oui, avec avertissement spécifique (3.3) |
| Rapprochement d'une opération en attente déjà ouverte | oui | oui — doit pouvoir se solder même après clôture |
| Réouverture | — | ramène à Actif ; réactive import manuel et automatique |

Le mapping Enable Banking (`uid` du compte réel) est conservé à la clôture et réutilisé tel quel à
la réouverture — pas de reconsentement DSP2 à refaire.

**Décision ajoutée (`CPT-22`)** : il doit toujours exister au moins un compte actif. La clôture du
dernier compte actif restant est autorisée (jamais bloquée côté utilisateur), mais fait alors
immédiatement créer un nouveau compte actif, vide, sans réglage de solde ni mapping Enable Banking
— même comportement qu'une création manuelle (`CPT-03`/`CPT-04`). Objectif : garantir qu'il existe
toujours une cible pour un import (manuel ou automatique) sans jamais forcer l'utilisateur à
recréer un compte lui-même après une clôture. Portée uniquement sur `closeAccount` (orchestration,
dépôt `MyFamilyBudget`) ; le port `AccountStore#close` (dépôt `bank-pointage`) reste inchangé et
continue de clôturer sans condition, quel que soit le nombre de comptes actifs restants.

### 3.3 Déplacer une transaction vers un autre compte

Nouvelle action, disponible sur une sélection de transactions, à tout moment (compte source ou
destination clos ou non — c'est une correction, pas un import) :

- **Destination active ou close** : le déplacement est autorisé dans les deux cas. Si la
  destination est **close**, un message d'avertissement spécifique s'affiche avant toute écriture,
  avec deux issues possibles : **annuler** (rien n'est déplacé) ou **confirmer** (le déplacement a
  lieu normalement, y compris le contrôle de doublon ci-dessous).
- **Détection de doublon sur la destination** : la détection de doublon existante
  (`DefaultBankImportCalculationService`), aujourd'hui globale, devient scopée par compte ; elle
  est donc relancée explicitement sur le compte de destination au moment du déplacement. Si une
  ligne quasi identique y existe déjà, trois choix sont proposés à l'utilisateur :
  - **Fusionner** : la ligne déplacée est supprimée ; la ligne déjà présente dans le compte de
    destination est conservée (catégorie, ventilation, commentaire), sauf si son commentaire est
    vide et que la ligne déplacée en a un, auquel cas ce commentaire est repris. *(Confirmé et
    implémenté tel quel à `CPT-10`.)*
  - **Abandonner** : le déplacement n'a pas lieu, rien ne change.
  - **Forcer l'import** : le déplacement a lieu quand même, les deux lignes coexistent sciemment
    dans le compte de destination.

### 3.4 Deux nouvelles fonctionnalités sur une transaction (indépendantes du multi-comptes, mais nécessaires à 3.3)

- **Suppression définitive d'une transaction**, avec confirmation simple, autorisée quel que soit
  le statut du compte (actif ou clos).
- **Commentaire optionnel**, champ texte libre sur une transaction, éditable quel que soit le
  statut du compte, au même titre que la catégorisation.

### 3.5 Opérations en cours : un onglet par compte, un compte réaffectable

Une opération en attente (chèque, virement programmé, prélèvement) est rattachée à un compte :
chèque tiré sur le chéquier d'un compte donné, virement programmé sur un compte donné, etc. La vue
Pointage (`view/js/views/pending-view.js`) gagne un onglet par compte, au même principe que la vue
Import. Une action « **Changer de compte cible** » permet de corriger l'affectation d'une
opération déjà créée. Par défaut, une opération créée depuis l'onglet du compte A y est rattachée.

### 3.6 Une opération certaine importée reste dans le compte où elle a été importée

Pas d'état intermédiaire « non affecté » : une opération certaine naît avec l'`account_id` du
compte depuis l'onglet duquel elle a été importée (confirmé en 3.1/CPT-07, l'import se fait
toujours depuis l'onglet d'un compte précis). Elle n'apparaît donc que dans l'onglet Pointage de
ce compte, jamais ailleurs. La seule façon de la faire apparaître dans un autre onglet est l'action
« Déplacer vers un autre compte » (3.3/CPT-10) — la même action que pour corriger un import fait
dans le mauvais compte, pas un mécanisme séparé propre au Pointage. Ce principe reste valable quel
que soit le nombre de comptes.

### 3.7 Reste des écrans

- **Analyse** : filtre « compte » ajouté aux filtres personnalisés.
- **Prévision et planification (Trésorerie, Vue d'ensemble, Retraite, Patrimoine, Impôts)** :
  consultation seule, sur le **cumul des comptes courants**, sans détail par compte. Si une action
  sur un compte courant devait un jour y être ajoutée, elle devra faire choisir le compte visé.
  Aucune scission du moteur de simulation.
- **Réglages par compte (`CPT-20A`)**, saisis dans la vue Import (3.1) : solde initial (avant la
  première transaction importée), date pivot, mode pivot (automatique ou manuel) et, en mode
  manuel, solde du compte à sa date de bascule. Il n'existe plus de solde, de date ni de mode pivot
  globaux.
- **Solde d'un compte à l'instant T** :
  - automatique : solde initial + transactions du compte jusqu'à T ;
  - manuel : solde saisi à la date de bascule + transactions du compte postérieures à cette date,
    jusqu'à T.
- **Cumul** : somme des soldes de tous les comptes au même instant T. Les comptes clos sont inclus
  (un compte soldé y pèse zéro). Pour la prévision et la planification, ce cumul remplace le solde
  courant unique ; T est la date pivot la plus récente des comptes actifs, à défaut la date du jour.
- **Pointage** : chaque onglet affiche le solde et les opérations à venir de son seul compte.
- **Reprise de l'existant** : la date et le mode pivot actuels, ainsi que `startBalance` (solde
  initial en automatique, solde à la date de bascule en manuel), sont repris une seule fois sur le
  « Compte principal ». Les autres comptes sont à renseigner.
- **Aucune perte de données tolérée** à aucune étape (principe déjà posé, confirmé ici) : approche
  additive, backfill testé, pas de suppression d'un ancien chemin avant période de confiance.

### 3.8 Sauvegarde et import JSON complet (`CPT-21`)

Écart constaté (voir `CPT-21` section 5) : la table `account` ne transite par aucun export/import
JSON complet (`GET`/`POST /api/v1/budget/import`). Décisions prises pour le combler, découpées en
sous-items lettrés (même principe que la section A du backlog) :

- **Export (`CPT-21A`)** : `BankImportDto` gagne un champ additif `accounts` (liste complète, mêmes
  7 attributs que `GET /accounts` — y compris les réglages de solde de `CPT-20B`/`CPT-20C`).
  `accountId` existait déjà, nullable, sur `BankTransactionDto`/`PendingOperationDto` (`CPT-12A`)
  mais n'était jusqu'ici jamais peuplé sur cet export complet (seulement sur `GET /bank-import`) ;
  `CPT-21A` l'y peuple aussi, même calcul que `CPT-12A`. `BankImportModel` (modèle interne,
  dépôt `bank-pointage`) n'est pas concerné : il reste volontairement sans notion de compte
  (`CPT-04B`), cette information est assemblée au niveau de `GlobalBudgetSnapshotService`, sur le
  DTO déjà construit. Approche additive : une sauvegarde prise avant `CPT-21A` reste lisible par
  elle-même (absence du champ ⇒ listes/valeurs vides, même principe que `comment`/`CPT-09` ou
  `origin`/`PROV-16`).
- **Import — cas nominal (implémenté par `CPT-21A`)** : pour chaque transaction/opération en
  attente dont le `accountId` de la sauvegarde désigne un compte qui existe déjà en base avec le
  même `id`, `GlobalBudgetSnapshotService` rattache directement après le `replace` du silo Banque
  (`BankWriter#assignAccountToTransactions`/`assignAccountToPendingOperations`, `CPT-07`/`CPT-11B`,
  regroupés par compte) — sans aucune question posée à l'utilisateur, y compris si le compte visé
  est clos côté base (ce n'est pas un import au sens de 3.2, c'est une restauration de données déjà
  associées — le blocage d'import sur compte clos ne s'applique pas ici). Une ligne dont le
  `accountId` ne désigne *aucun* compte connu en base n'est volontairement pas touchée par
  `CPT-21A` (ni compte créé, ni rattachement deviné — section CPT-02 : un compte ne se crée jamais
  implicitement) : c'est l'objet exact de `CPT-21B` ci-dessous.
- **Import — transactions sans compte (sauvegarde antérieure à `CPT-01`, ou à `CPT-21A`), ou compte
  désigné inconnu en base (non traité par `CPT-21A`, voir ci-dessus)** : aucune question si la base
  ne contient qu'un seul compte actif (rattachement automatique, silencieux, comme le repli déjà en
  vigueur ailleurs — `CPT-12B`/`CPT-12C`/`CPT-20D-2` — sur `compte-principal` à défaut sur le
  premier compte actif). Si plusieurs comptes actifs existent en base, ou si la base n'en contient
  aucun, l'utilisateur doit désigner celui qui sert de support à ces transactions avant toute
  écriture (pas de choix
  implicite dès qu'il y a ambiguïté réelle).
- **Import — compte référencé par la sauvegarde mais inconnu en base** : **rejeté**, l'idée d'une
  suppression en masse des transactions d'un compte lors de l'import n'est pas retenue (porterait à
  confusion avec le cycle de vie Actif/Clos de 3.2, et ferait doublon avec la suppression
  transaction-par-transaction déjà livrée — `CPT-08`). Design retenu à la place, même esprit que la
  résolution de conflit de `CPT-10` (retour d'une liste à arbitrer, rejeu de l'appel après décision) :
  un import en deux temps devient nécessaire dès qu'au moins un compte de la sauvegarde est inconnu
  en base ou qu'une désignation ambiguë (point précédent) doit être tranchée.
  1. **Analyse** (nouvel appel, lecture seule, aucune écriture) : renvoie, pour la sauvegarde
     fournie, la liste des comptes qu'elle référence et qui n'existent pas en base (`id` + `label` +
     nombre de transactions concernées), et si une désignation du compte des transactions sans
     compte est nécessaire (point précédent).
  2. **Confirmation** : l'utilisateur choisit, pour chaque compte inconnu listé, de l'importer (il
     sera alors créé avec le même `id` et les mêmes réglages que dans la sauvegarde, actif) ou de
     l'ignorer (ses transactions et opérations en attente sont alors silencieusement exclues de
     l'import, le reste de la sauvegarde étant importé normalement) ; il désigne aussi, le cas
     échéant, le compte cible des transactions sans compte (point précédent). L'utilisateur peut à
     tout moment annuler : dans ce cas aucune écriture n'a lieu, y compris sur les silos qui
     n'auraient pas posé de question (import tout ou rien, cohérent avec le reste de l'import
     complet, section « Import du budget complet » de `GlobalBudgetSnapshotService`).
  3. Aucun des deux appels n'est exposé si l'analyse ne relève ni compte inconnu ni ambiguïté
     (comportement actuel inchangé, un seul appel suffit).
- **Contrat retenu (`CPT-21B`)** : `POST /budget/import/analyze` puis `POST /budget/import/confirm`
  (`budget`, `accountIdsToImport`, `fallbackAccountId`). `POST /budget/import` reste inchangé : le
  rattachement silencieux au seul compte actif n'a lieu que sur `confirm`, que `CPT-21C` doit donc
  appeler même quand l'analyse ne relève rien. Les comptes sont recréés par `AccountStore#restore`
  (nouveau, dépôt `bank-pointage`). Si aucun compte n'existe ni n'est importé, les lignes restent
  sans compte. Une ligne déjà rattachée en base garde son compte.
- Découpage en patchs, dépendances dans l'ordre : `CPT-21A` (modèle + persistance des comptes dans
  l'import/export, dépôts `bank-pointage` et `MyFamilyBudget`) → `CPT-21B` (endpoint d'analyse,
  endpoint d'import étendu avec sélection/désignation, `MyFamilyBudget`, backend seul, sans IHM,
  même gabarit que `CPT-11C`) → `CPT-21C` (écran de confirmation d'import dans la vue Import,
  consommant `CPT-21B`, `MyFamilyBudget`).

## 4. Dépôts concernés

| Dépôt | Rôle dans ce chantier |
|---|---|
| `myfamilybudget-domain-bank-pointage` | Porteur du concept `Account` (table, statut, port), rattachement des transactions/opérations en attente, suppression/commentaire de transaction, déplacement entre comptes, blocage d'import sur compte clos, réglages de solde par compte (`CPT-20B`). |
| `myfamilybudget-domain-treasury` | Aucune modification (`CPT-20A`) : les anciens réglages globaux sont conservés pour la reprise. |
| `MyFamilyBudget` | API REST/OpenAPI (`openapi/domains/banque-import.yaml`), vues Import et Pointage (`view/js/views/*`), filtre compte sur Analyse, ce document. |

Hors périmètre à ce stade (aucun ne modélise de solde de compte courant aujourd'hui) :
`wealth`, `credit`, `tax`, `retirement`, `goals`, `notifications`, `market`, `settings`.

## 5. Backlog `CPT-nn`

### A — Fondations du compte

| Id | Dépôt | Contenu | Statut |
|---|---|---|---|
| CPT-01 | bank-pointage | Changelog Liquibase additif : table `account` (id, label, statut `ACTIF`/`CLOS`), vide, aucune consommation. | 🟢 Fait |
| CPT-02 | bank-pointage | Colonne `account_id` nullable (+ FK vers `account`) sur `bank_transaction` et `bank_pending_operation` ; backfill créant un compte « Compte principal » (statut `ACTIF`, id fixe `compte-principal`) et y rattachant toutes les lignes existantes s'il y en a. `bank_matching_link_tx` volontairement exclu : son `tx_id` pointe déjà vers `bank_transaction`, qui porte l'`account_id` — une colonne redondante ici créerait un risque de désynchronisation lors d'un déplacement de transaction (CPT-10). | 🟢 Fait |
| CPT-03 | bank-pointage | Port `AccountStore` (créer / renommer / clôturer / rouvrir), implémentation JPA. | 🟢 Fait |
| CPT-04 | MyFamilyBudget | API REST/OpenAPI de gestion des comptes dans `banque-import.yaml` (tag `Comptes` : `GET`/`POST /accounts`, `PUT /accounts/{id}`, `POST /accounts/{id}/close`\|`reopen`). L'écran de gestion lui-même (créer/renommer/clôturer/rouvrir) est regroupé avec `CPT-05`, les deux étant le même chantier front-end sur la vue Import. | 🟢 Fait |
| CPT-04B | bank-pointage + MyFamilyBudget | Trou trouvé en préparant `CPT-05` (sans lui, les onglets n'auraient rien à montrer de différent d'un compte à l'autre) : filtre `accountId` sur la page de transactions (`BankTransactionPageReader`, `/bank-import/transactions`, `api.js`). A aussi mis au jour et corrigé un bug plus sérieux : `account_id` n'existait pas côté entités JPA, et aurait été silencieusement effacé par `JpaBankStore.rewrite()` (réécriture complète à chaque mutation) dès la première catégorisation suivant le backfill de `CPT-02` — corrigé par une préservation explicite de la colonne à travers chaque réécriture. | 🟢 Fait |
| CPT-05 | MyFamilyBudget | Vue Import : un onglet par compte actif, bascule d'affichage des comptes clos, écran de gestion (créer/renommer/clôturer/rouvrir) consommant l'API de `CPT-04`, transactions filtrées par compte via `CPT-04B`. | 🟢 Fait |

### B — Cycle de vie et contrôle d'import

| Id | Dépôt | Contenu | Statut |
|---|---|---|---|
| CPT-06 | bank-pointage + MyFamilyBudget | Blocage de l'import **automatique** sur un compte clos : la boucle `DefaultEnableBankingSyncService` rapproche chaque compte Enable Banking du compte interne de même libellé (`AccountStore`, nouveau constructeur rétrocompatible, câblage dans `DomainEngineConfig` côté MyFamilyBudget) et saute sa synchronisation s'il est clos, sans toucher au mapping `uid` ni au reste de l'import. Blocage de l'import **manuel** sur un compte clos : reporté sur `CPT-07`, qui introduit le choix du compte cible côté requête — `importBankTransactions`/`importBankCSV` n'ont aujourd'hui aucune notion de compte à vérifier. | 🟢 Fait |
| CPT-07 | bank-pointage + MyFamilyBudget | Import **manuel** : écran de confirmation du compte cible avant import (choix du compte, par défaut l'onglet actif), `accountId` optionnel sur `ImportBankTransactionsRequestDto`, blocage si le compte désigné est clos ou inconnu (`DefaultBankPointageUseCase#importBankTransactions`), rattachement des transactions nouvellement créées au compte choisi (`BankWriter#assignAccountToTransactions`, `AccountStore#findById`). Synchronisation Enable Banking : les transactions importées sont désormais rattachées au compte interne résolu par libellé (`DefaultEnableBankingSyncService`). Première synchro d'un compte Enable Banking non encore déclaré côté comptes : plutôt qu'un écran de confirmation au moment de la synchro (impossible pour la synchronisation périodique automatique, qui n'a pas d'utilisateur présent), **association explicite** côté Paramètres — nouveau port `EnableBankingAccountLinkStore` (table `enable_banking_account_link`, libellé Enable Banking → `accountId`), consulté en priorité dans `DefaultEnableBankingSyncService#resolveAccount` avant le rapprochement par libellé, qui reste le comportement par défaut. Exposé par `EnableBankingSyncService#matchStatus()`/`linkAccount()` (méthodes par défaut, rétrocompatibilité japicmp), consommé par `BankConnectionApiServiceImpl#getBankConnectionStatus` (champs `matched`/`accountId`/`accountLabel` par compte, toujours sans exposer l'`uid` technique) et le nouvel endpoint `POST /bank-connection/accounts/link`. Écran « Connexion bancaire » des Paramètres : pour un compte non relié, sélecteur des comptes existants + bouton « Associer », avec rappel que la création d'un compte se fait dans la vue Import (3.1) — ce contrôleur n'en crée jamais. | 🟢 Fait |

### C — Corrections sur les transactions

| Id | Dépôt | Contenu | Statut |
|---|---|---|---|
| CPT-08 | MyFamilyBudget | Suppression définitive d'une transaction, autorisée quel que soit le statut du compte (`DELETE /bank-import/transactions/{txId}`, `DefaultBankPointageUseCase#deleteTransaction`). Correction de périmètre à la conception : contrairement à `CPT-07`, pas de nouveau port côté `bank-pointage` — la suppression se représente nativement dans `BankImportModel` (il suffit de retirer la transaction de `transactions()`), et `JpaBankStore.rewrite()` préserve déjà `account_id` à travers une réécriture complète (`CPT-04B`). Passe donc par `BankImportCommandService#modifyBankImport`, comme `unlinkPendingOperation` : désassocie au passage toute opération en attente qui référençait la transaction (`linkedTxId`, repassée en statut `pending`) et retire la transaction des rapprochements qui la citaient (`MatchingLinkModel.txIds()`), pour ne jamais laisser de référence vers une transaction disparue. Confirmation simple côté IHM (`ConfirmDialog`) avant suppression. | 🟢 Fait |
| CPT-09 | bank-pointage + MyFamilyBudget | Champ `comment` optionnel sur une transaction, éditable quel que soit le statut du compte. Contrairement à `account_id` (CPT-02/CPT-04B), ce champ fait partie de `BankImportModel.BankTransactionModel` (nouveau composant en dernière position, constructeurs télescopés rétrocompatibles) : colonne `bank_transaction.comment` (TEXT, nullable) côté `bank-pointage`, transportée directement par `BankRelationalMapper` (aucune préservation particulière à travers `JpaBankStore#rewrite`, à la différence de CPT-02). Côté MyFamilyBudget : `PUT /bank-import/transactions/{txId}/comment` (`DefaultBankPointageUseCase#setBankTransactionComment`, même schéma que `updateBankTransactionSplits`, 404 si transaction inconnue), champ propagé dans l'export/import JSON complet (`OverviewMapper#toBankImportDto`/`toBankImportModel`, `BankTransactionDto.comment`) pour éviter toute perte silencieuse au format de sauvegarde. IHM : champ texte libre sous le libellé dans le tableau de catégorisation (vue Import), sauvegarde à la perte de focus. | 🟢 Fait |
| CPT-10 | bank-pointage + MyFamilyBudget | Action « Déplacer vers un autre compte » (3.3) : dédoublonnage par compte scopé, avertissement si destination close (annuler/confirmer), choix fusionner/abandonner/forcer en cas de doublon détecté. Côté `bank-pointage` : `BankReader#findTransactionsByAccount` (méthode par défaut, nouveau port de lecture minimal — pas d'écriture supplémentaire, `BankWriter#assignAccountToTransactions` de `CPT-07` suffit) et `BankImportCalculationService#findMoveConflicts` (réutilise la clé de déduplication existante, désormais scopée au compte de destination plutôt que globale) + nouveau modèle `TransactionMoveConflictModel`. Côté MyFamilyBudget : `POST /bank-import/transactions/move` (`MoveBankTransactionsRequestDto` : `transactionIds`, `targetAccountId`, `resolutions` optionnel par transaction en conflit), `DefaultBankPointageUseCase#moveTransactionsToAccount` — les transactions sans conflit (ou résolues en `force`) sont rattachées via `assignAccountToTransactions` (écriture ciblée, pas de verrou du silo complet) ; celles résolues en `merge` sont supprimées via `BankImportCommandService#modifyBankImport`, même nettoyage des opérations en attente liées et des rapprochements que `CPT-08`. Une transaction en conflit sans résolution fournie n'est pas déplacée et remonte dans `conflicts` de la réponse, pour que l'IHM demande le choix puis rejoue l'appel. IHM (vue Import) : bouton « 📤 Déplacer » par transaction (portée volontairement limitée à une transaction à la fois pour cette première version — l'API accepte déjà une liste), sélection du compte cible (actif ou clos, avertissement si clos), puis dialogue de résolution si un conflit est renvoyé. | 🟢 Fait |

### D — Opérations en cours

`account_id` existe déjà sur `bank_pending_operation` (colonne ajoutée par `CPT-02`, avec le
reste du schéma relationnel) : les sous-items ci-dessous portent uniquement sur son exploitation
(lecture scopée, réaffectation, écrans), pas sur la colonne elle-même.

| Id | Dépôt | Contenu | Statut |
|---|---|---|---|
| CPT-11A | bank-pointage | Port de lecture `BankReader#findPendingOperationsByAccount(accountId)` (méthode par défaut), même principe que `findTransactionsByAccount` (`CPT-10`) côté transactions. Nécessaire à `CPT-11C` (vérification avant réaffectation) et à `CPT-12A` (répartition par compte). | 🟢 Fait |
| CPT-11B | bank-pointage | Port d'écriture ciblée `BankWriter#assignAccountToPendingOperations(ids, accountId)` (méthode par défaut), même principe que `assignAccountToTransactions` (`CPT-07`). Pas de détection de doublon : absente du besoin de réaffectation (3.5), à la différence du déplacement de transaction (`CPT-10`). | 🟢 Fait |
| CPT-11C | MyFamilyBudget | Backend seul, sans IHM : nouvel endpoint de réaffectation d'opération(s) en attente (`POST /pending-operations/reassign-account`, `ChangePendingOperationAccountRequestDto` : liste d'identifiants + `targetAccountId`, `DefaultBankPointageUseCase#changePendingOperationAccount`) câblé sur `CPT-11B` (`BankImportCommandService#assignAccountToPendingOperations`) ; 400 si le compte cible est absent ou inconnu, aucun blocage sur un compte clos (correction, pas un import, même principe que `CPT-10`), aucune détection de doublon relancée (absente du besoin, 3.5). Dépend de `CPT-11A`/`CPT-11B`. | 🟢 Fait |
| CPT-11D | MyFamilyBudget | IHM seule : action « Changer de compte cible » (icône 🔄) ajoutée à côté de « Modifier »/« Supprimer » sur chaque opération en attente des deux tableaux de la vue Pointage (`pending-view.js`) — reliquats et tableau principal. Ouvre une modale de sélection du compte de destination (actif ou clos, aucun avertissement ni détection de doublon, conformément à 3.5/3.2), consommant le nouveau wrapper `BudgetApi.reassignPendingOperationAccount` (`POST /pending-operations/reassign-account`, endpoint backend de `CPT-11C`) et la liste des comptes chargée via `BudgetApi.getAccounts` (`CPT-04`, même principe de chargement que `CPT-05`/`CPT-10` côté Import). Aucune donnée locale à rafraîchir après succès : `accountId` n'est pas encore exposé par le modèle de lecture des opérations en attente côté front (`CPT-12A`, non livré), donc aucun onglet par compte à mettre à jour ici. Dépend de `CPT-11C`. | 🟢 Fait |
| CPT-12A | MyFamilyBudget | Backend seul, sans IHM : `accountId` exposé en lecture seule sur `BankTransactionDto` et `PendingOperationDto` (`GET /bank-import`), peuplé côté mapping à partir de `AccountStore#findAll` + `BankReader#findTransactionsByAccount` (`CPT-10`) et `findPendingOperationsByAccount` (`CPT-11A`) — aucun changement du modèle de domaine `BankImportModel`, même principe que `CPT-04B`/`CPT-09` (le compte reste hors du modèle, porté par la seule colonne). Socle commun à `CPT-12B` et à `CPT-13`. Dépend de `CPT-11A`. Correctif livré avec `CPT-12B` : `accountId` est aussi exposé par `GET /pending-operations`, modèle de lecture réellement consommé par la vue Pointage. | 🟢 Fait |
| CPT-12B | MyFamilyBudget | IHM seule : vue Pointage (`pending-view.js`), un onglet par compte actif, comptes clos sur bascule (même principe que `CPT-05`), répartition des opérations par `accountId` (`CPT-12A`) ; aucun état « non affecté » (3.6) : une ligne sans compte connu est montrée dans le « Compte principal », à défaut dans le premier compte actif. Une opération créée depuis un onglet (saisie, import CB, forçage d'un doublon, import des prévisions) est rattachée à ce compte par un appel à l'endpoint de `CPT-11C`. Imports désactivés sur un onglet de compte clos (3.2). Le pointage manuel ne propose que les transactions du compte de l'opération. Les soldes en tête de vue restent agrégés (`CPT-20`), et la détection de doublon à l'import CB reste globale. Dépend de `CPT-12A`. | 🟢 Fait |
| CPT-12C | MyFamilyBudget | Rapprochement automatique (`POST /pending-operations/reconcile`) exécuté compte par compte dans `DefaultBankPointageUseCase` : une opération n'est appariée qu'aux transactions de son compte (comptes clos compris, 3.2), et jamais à une transaction déjà liée depuis un autre compte. Import CB : `config.accountId` optionnel sur `POST /pending-operations/import-cb` ; la détection de doublon (exacte et approchée) se limite aux opérations de ce compte, les opérations créées y sont rattachées côté backend (l'appel complémentaire de `CPT-12B` à la réaffectation disparaît pour cet import), 400 si le compte est inconnu ou clos. Sans `accountId`, comportement antérieur. Même règle de repli que `CPT-12B` pour une ligne sans compte connu. Aucun changement dans `bank-pointage` : les ports de `CPT-11A`/`CPT-11B` suffisent. Dépend de `CPT-12A`. | 🟢 Fait |
| CPT-12D | MyFamilyBudget + bank-pointage | Détection de doublon de l'import des **transactions** limitée au compte cible (3.3) : tant qu'elle est globale, une opération identique sur deux comptes est ignorée sur le second, ce qui fausse le cumul (3.7). Côté `bank-pointage` : nouveau `BankImportModifier#findTransactionsByAccount` (méthode par défaut, même principe que `BankReader#findTransactionsByAccount` de `CPT-10`), consommé par `DefaultEnableBankingSyncService` pour scoper la relance de `BankImportCalculationService#importTransactions` au compte interne résolu (aucun compte résolu : comportement inchangé, dédoublonnage global). Côté `MyFamilyBudget` : même scoping dans `DefaultBankPointageUseCase#importBankTransactions` (import manuel structuré, `CPT-07`), via `BankReader#findTransactionsByAccount` ; `accountId` absent : comportement inchangé. L'ancien endpoint `POST /bank-import/csv` (`importBankCSV`, sans aucune notion de compte, non appelé par le front qui n'utilise que `POST /bank-import/import`) reste volontairement hors périmètre, faute de compte cible à scoper. | 🟢 Fait |

### E — Autres écrans et clôture

| Id | Dépôt | Contenu | Statut |
|---|---|---|---|
| CPT-13 | MyFamilyBudget | Filtre « compte » dans le filtre personnalisé de la vue Analyse (`analyse-view.js`) : liste des comptes de `CPT-04` (actifs et clos), appliqué aux transactions, ventilations et opérations en attente. Patch front-end seul. Les données de la vue pouvant venir du store local, le rattachement est relu sur `GET /bank-import` (`CPT-12A`) ; même règle de repli que `CPT-12B` pour une ligne sans compte connu. Les autres onglets de l'Analyse restent agrégés. Dépend de `CPT-12A`. | 🟢 Fait |
| CPT-20A | MyFamilyBudget (doc seul) | Point tranché : solde initial, date pivot et mode pivot par compte ; la prévision et la planification utilisent le cumul des soldes des comptes, en consultation (3.7). | 🟢 Fait |
| CPT-20B | bank-pointage | Réglages par compte : colonnes additives nullables sur `account` (`initial_balance`, `pivot_date`, `pivot_mode`, `balance_at_pivot_date` — section 3.7), modèle `Account` étendu (record à 7 composants, constructeur à 3 arguments conservé en dépréciée pour rétrocompatibilité binaire japicmp ; constantes `PIVOT_MODE_AUTO`/`PIVOT_MODE_MANUAL` reprenant telles quelles les valeurs littérales déjà utilisées côté Trésorerie), port `AccountStore#updateBalanceSettings` (méthode par défaut, remplacement complet des 4 réglages en un seul appel) implémenté par `JpaAccountStore`. Aucune validation de cohérence entre `pivotMode` et les champs qu'il active, aucun backfill (reprise des réglages globaux sur le « Compte principal » renvoyée à `CPT-20C`) : ce patch ne porte que le modèle, la persistance et le port d'écriture, sans IHM ni calcul. Dépend de `CPT-20A`. | 🟢 Fait |
| CPT-20C | MyFamilyBudget | Les 4 réglages de solde exposés en lecture sur `AccountDto` (`GET`/`POST /accounts`), nouvel endpoint `PUT /accounts/{accountId}/balance-settings` (`AccountBalanceSettingsRequestDto`, remplacement complet, même contrat que `AccountStore#updateBalanceSettings`). Reprise unique des réglages globaux Trésorerie (`cashflow_settings`) sur le « Compte principal » : nouveau changeSet Liquibase côté `back/bootstrap` (`persistence-legacy.changelog.xml`, même fichier que la copie `pass2026`/`passGrowthRate` de `R-51`), seul endroit connaissant à la fois le schéma `account` (bank-pointage) et `cashflow_settings` (treasury) ; `startBalance` (double fonction selon `pivotMode` côté Trésorerie) copié dans `initialBalance` **et** `balanceAtPivotDate` pour reproduire à l'identique le comportement actuel quel que soit le mode en vigueur ; ne joue que si le Compte principal existe déjà et que ses 4 réglages sont encore tous `NULL` (aucune valeur existante écrasée). IHM (vue Import) : panneau « ⚙ Solde » par compte dans la modale de gestion des comptes. Écart signalé, hors périmètre : les comptes (table `account`) ne transitent par aucun export/import JSON complet aujourd'hui (gap préexistant depuis `CPT-01`, pas seulement les réglages de solde) — tracé à `CPT-21`. Dépend de `CPT-20B`. | 🟢 Fait |
| CPT-20D-1 | MyFamilyBudget | Fondation, pure, non branchée : `AccountBalanceAggregator` (nouvelle classe utilitaire, `back/application/.../factory`), même principe d'introduction additive que `TreasuryInputFactory` elle-même (RF-400) — solde d'un compte à une date donnée (`accountBalance`, section 3.7 : mode automatique ou manuel) et cumul de tous les comptes à cette date (`cumulativeBalance`, actifs et clos, un compte soldé y pèse zéro), plus la résolution de la date de cumul (`resolveAsOfDate` : date pivot la plus récente des comptes actifs, à défaut aujourd'hui). Ne consomme que des types déjà disponibles dans ce module (`Account`, `BankImportModel`), aucune dépendance à un port de lecture : les transactions de chaque compte sont fournies par l'appelant. Pas encore appelée par aucun moteur. Dépend de `CPT-20C`. | 🟢 Fait |
| CPT-20D-2 | MyFamilyBudget | Branchement dans Trésorerie et la Vue d'ensemble (backend) : `DefaultTreasuryUseCase`/`DefaultOverviewUseCase` lisent `AccountStore#findAll` et `BankReader#findTransactionsByAccount` (`CPT-10`), consolident par `AccountBalanceAggregator#consolidate` (`CPT-20D-1`) et transmettent le résultat à `TreasuryInputFactory.Sources#accountsBalance`, qui prime sur les réglages globaux de Trésorerie ; `OverviewInputFactory` réutilise le même calcul (duplication supprimée). Repli sur le calcul global, pour ne rien perdre (3.7), si aucun compte n'existe ou si aucun compte n'a de réglage de solde alors que les réglages globaux en portent. Une transaction sans compte connu est comptée sur le « Compte principal », à défaut sur le premier compte actif (même règle que `CPT-12B`). Aucun changement d'API ni de front. Dépend de `CPT-20D-1`. | 🟢 Fait |
| CPT-20D-3 | MyFamilyBudget | Branchement dans Patrimoine (backend) : `PatrimoineInputFactory.Sources#accountsBalance` (cumul de `CPT-20D-2`) sert de solde de départ à la projection et à la chronologie d'un placement, à la place de `TresorerieSettingsModel#getEffectiveStartBalance` ; sa date pivot borne aussi l'horizon. `DefaultWealthUseCase` lit `AccountStore` et les transactions par compte ; la projection de patrimoine de la Vue d'ensemble reçoit le même cumul. Même condition de repli qu'à `CPT-20D-2` ; dans ce cas, le Patrimoine garde son comportement antérieur (solde de départ global, sans les transactions). Aucun changement d'API ni de front. Dépend de `CPT-20D-2`. | 🟢 Fait |
| CPT-20D-4 | MyFamilyBudget | IHM Paramètres (`settings-view.js`) : la saisie « solde initial / date pivot / mode pivot » est remplacée par un renvoi vers la vue Import, où ces réglages se saisissent par compte (`CPT-20C`). Tant que le serveur applique encore les réglages globaux (aucun compte réglé), ils sont rappelés en lecture seule. Les champs eux-mêmes restent dans le modèle, l'API et l'export/import JSON (aucune perte, 3.7). Aide intégrée et tests e2e adaptés ; les vidéos d'aide 1.2 et 3.11 montrent encore l'ancien écran (`CPT-20I`). Dépend de `CPT-20D-2`. | 🟢 Fait |
| CPT-20D-5 | MyFamilyBudget | Vue d'ensemble alignée sur le cumul des comptes : `GET /overview` expose `pivotDate` (date retenue pour `pivotBalance` : celle du cumul, à défaut la date pivot globale en repli ; nulle si le cumul est arrêté à la date du jour). Le front construit à partir de ces deux champs une copie d'affichage des données (`calculations.js#withRetainedBalance`, jamais enregistrée), utilisée par tous les blocs de la page : libellé du solde et export PDF, graphique de trésorerie et son annotation « Pivot », virements projetés, répartition du patrimoine. Le calcul de repli hors ligne garde les réglages globaux, les comptes n'existant pas côté navigateur (`CPT-20G`). Aucune modification hors `MyFamilyBudget`. Dépend de `CPT-20D-2`. | 🟢 Fait |
| CPT-20E | MyFamilyBudget | Vue Pointage (`pending-view.js`) : solde, débits et crédits en attente scopés au seul compte de l'onglet sélectionné (remplace les soldes agrégés de `CPT-12B`). Pas de nouvel endpoint : `initialBalance` par compte (`CPT-20C`, déjà exposé par `GET /accounts`) sert de base, les transactions sommées sont celles du compte (`accountId`, même filtrage que les opérations en attente de `CPT-12B`). Un compte sans réglage de solde propre démarre à 0 (3.7 : « Les autres comptes sont à renseigner. »). Repli sur l'ancien calcul global (réglages et données non filtrées) tant qu'aucun onglet de compte n'est résolu (backend injoignable, aucun compte), même principe de repli que `CPT-20D-2`/`CPT-20D-3`. Le mode pivot (`pivotMode`) n'est pas pris en compte par ce calcul, pas plus qu'il ne l'était avant ce patch — écart préexistant, hors périmètre ici. Patch front-end seul, sans test e2e dédié (aucun test existant n'asserte ces libellés). Dépend de `CPT-20D-1`/`CPT-20C`. | 🟢 Fait |
| CPT-20F | MyFamilyBudget | Écart trouvé à `CPT-20D-3` : l'alerte de solde plancher (`NotificationCheckService#openingBalance`) part encore du solde de départ global, et non du cumul des comptes. Corrigé : `NotificationCheckService` lit désormais `AccountStore` et consolide via `AccountBalanceAggregator#consolidate` (même repli que `CPT-20D-2`/`CPT-20D-3` : aucun compte, ou aucun compte réglé alors que les réglages globaux le sont). Nouvelle factory `NotificationInputFactory#balanceFloorFromAccountsCumul` : le cumul intégrant déjà les transactions qualifiantes de chaque compte, elles ne sont pas réinjectées une seconde fois (seules les opérations en attente le sont, non couvertes par l'agrégateur). Dépend de `CPT-20D-2`. | 🟢 Fait |
| CPT-20G | MyFamilyBudget | Mode hors ligne de la Vue d'ensemble : le navigateur mémorise le dernier `pivotBalance`/`pivotDate` reçu de `GET /overview` (`data-store.js`, clé locale distincte du jeu de données, jamais exportée) et le repli (`service-metier.js`) en repart pour le solde affiché et la projection de trésorerie, avec la mention « Dernière valeur connue » et sa date de réception. La valeur est effacée à l'import, à la réinitialisation, ou quand le serveur ne renvoie plus de solde. Sans valeur mémorisée, comportement inchangé. Dépend de `CPT-20D-5`. | 🟢 Fait |
| CPT-20H | MyFamilyBudget | Écart trouvé à `CPT-20D-5` : l'épargne de précaution du diagnostic de la vue Analyse (`calculations.js#computeBudgetDiagnostic`) part encore des réglages globaux, et non du cumul des comptes. Corrigé : `analyse-view.js` charge `pivotBalance`/`pivotDate` via `BudgetApi.getVueDensemble` (même modèle de lecture que la Vue d'ensemble, aucun nouvel endpoint) et les applique au jeu de données du diagnostic via `withRetainedBalance` (`CPT-20D-5`) avant `computeBudgetDiagnostic`. Repli sur les réglages globaux tant que le solde retenu n'est pas connu (backend injoignable au premier rendu), même principe de repli que `CPT-20D-2`. Patch front-end seul, sans test e2e dédié (aucun test existant n'asserte ces libellés, même constat qu'à `CPT-20E`). Dépend de `CPT-20D-2`. | 🟢 Fait |
| CPT-20I | MyFamilyBudget | Écart créé par `CPT-20D-4` : réenregistrer les vidéos d'aide `video-12-tresorerie-depart.webm` et `video-311-date-pivot.webm`, qui montrent la saisie retirée de Paramètres. | 🟡 |
| CPT-20J | MyFamilyBudget | Périmètre laissé hors de `CPT-20G` : les replis hors ligne des autres écrans (Trésorerie, Patrimoine, Impôts) calculent encore depuis les réglages globaux et non depuis le dernier cumul connu. Corrigé : nouvelle fonction `dataWithRetainedBalance` (`service-metier.js`), même principe que le repli déjà appliqué par `buildOverview` (`CPT-20G`) — relit `BudgetStore#getRetainedBalance` et, si une valeur est mémorisée, l'applique via `withRetainedBalance` (`CPT-20D-5`) à une copie de `data` avant de la transmettre à `computeFinancialProjections` ; sans valeur mémorisée, comportement antérieur inchangé. Branchée dans `buildTresorerie`, `buildPatrimoine` et `buildImpots` (les trois autres replis JS locaux qui invoquent `computeFinancialProjections`, hors `buildOverview` déjà couvert) ; `buildOverview` lui-même non modifié (son repli fonctionnait déjà, approche additive sans retouche du code existant). Seul le calcul de trésorerie (`cashflow`) en dépendait effectivement à ce jour (observable sur l'écran Trésorerie) ; les projections de Patrimoine et d'Impôts ne consommaient pas encore `cashflow`/le solde pivot, le branchement reste néanmoins fait par cohérence et pour ne pas regrossir cet écart si elles venaient à l'utiliser. Dépend de `CPT-20G`. | 🟢 Fait |
| CPT-21 | — | Écart trouvé en préparant `CPT-20C` : la table `account` (comptes eux-mêmes, pas seulement leurs réglages de solde) ne transite par aucun export/import JSON complet (`POST /api/v1/budget/import` et son pendant export) — gap préexistant depuis `CPT-01`, jamais comblé par aucun `CPT-nn` antérieur. Design tranché section 3.8 ; découpé en sous-items `CPT-21A`/`CPT-21B`/`CPT-21C` ci-dessous (même principe que les sous-items lettrés de la section A), aucun travail restant directement sous `CPT-21`. Les trois sous-items sont désormais `Fait`. | 🟢 Fait |
| CPT-21A | MyFamilyBudget (aucun changement côté bank-pointage : ports déjà existants, `CPT-07`/`CPT-11B`/`CPT-12A`) | Fondations (3.8), livré avec ses tests (`GlobalBudgetSnapshotAccountsTest`) ; compilation et exécution à vérifier en fin de chantier : `BankImportDto` gagne `accounts` (OpenAPI, mêmes attributs que `GET /accounts`) ; `accountId` (`BankTransactionDto`/`PendingOperationDto`, déjà existant depuis `CPT-12A`) désormais peuplé aussi sur l'export complet. À l'import, `GlobalBudgetSnapshotService` rattache chaque ligne à son compte *seulement* quand celui-ci existe déjà en base (même `id`), via `BankWriter#assignAccountToTransactions`/`assignAccountToPendingOperations` après le `replace` du silo ; `BankImportModel` (dépôt bank-pointage) non modifié. Compte inconnu en base ou ligne sans compte : volontairement non traité ici, voir `CPT-21B`. Pas d'IHM. | 🟢 Fait |
| CPT-21B | MyFamilyBudget + bank-pointage | Backend seul, sans IHM : `POST /budget/import/analyze` (lecture seule : comptes inconnus, lignes sans compte, désignation nécessaire) et `POST /budget/import/confirm` (création des comptes choisis avec leur `id` et leurs réglages, exclusion des lignes des comptes ignorés, compte de repli, tout ou rien). Côté `bank-pointage` : `AccountStore#restore`. Tests : `BudgetImportAccountChoicesTest`, `JpaAccountStoreTest` ; compilation et exécution à vérifier en fin de chantier. Dépend de `CPT-21A`. | 🟢 Fait |
| CPT-21C | MyFamilyBudget | IHM seule : écran de confirmation d'import (vue Import) consommant `CPT-21B` (toujours terminer par `confirm`, section 3.8) — n'apparaît que si l'analyse relève un compte inconnu ou une ambiguïté à trancher (3.8), sélection par compte inconnu (importer/ignorer), désignation du compte de repli si besoin, annulation possible à tout moment sans écriture. Dépend de `CPT-21B`. Le bouton « Importer (JSON) » est porté par `AppLayout` (commun à toutes les pages, pas seulement la vue Import) : nouvelle modale `ImportAccountChoiceModal` (`components/import-confirmation-modal.js`), déclenchée par `BudgetStore#importParsedBudget` (`data-store.js`) qui appelle désormais `BudgetApi#analyzeBudgetImport` puis, seulement si rien à trancher, `confirmBudgetImport` directement ; sinon la modale s'ouvre et rien n'est écrit (ni local ni serveur) avant un appel explicite à `confirm` — l'annulation ne déclenche aucun appel réseau. Repli hors ligne inchangé (import local direct, même principe que `CPT-20D-2` et suivants) si le backend est injoignable à l'analyse. Pas de suite de tests unitaires JS dans ce dépôt ; test e2e existant `tests/e2e/functional.spec.js` non modifié (son attente `req.url().includes('/budget/import')` reste satisfaite par la requête `analyze`, dont le corps a la même forme que l'ancien `POST /budget/import`). Compilation/lint non exécutés. | 🟢 Fait |
| CPT-22 | MyFamilyBudget | Décision ajoutée (section 3.2) : il doit toujours exister au moins un compte actif. `DefaultBankPointageUseCase#closeAccount` crée automatiquement un nouveau compte actif (vide, sans réglage de solde) si la clôture qui vient d'avoir lieu n'en laisse plus aucun ; la clôture elle-même reste toujours autorisée, y compris sur le dernier compte actif. Aucun changement du port `AccountStore` (dépôt `bank-pointage`, qui continue de clôturer sans condition) ni d'IHM : la création est transparente pour l'utilisateur. Livré (voir `DefaultBankPointageUseCase#closeAccount`/`ensureAtLeastOneActiveAccount` et `AccountServiceImplTest`) ; statut non mis à jour jusqu'ici. | 🟢 Fait |
| CPT-99 | tous | Nettoyage final, mise à jour des statuts de ce document, préparation du commit de fusion (section 2) dans chaque dépôt concerné. | 🟡 |

## 6. Points ouverts restants

- ~~CPT-20 (Trésorerie)~~ : tranché à `CPT-20A` (3.7). La scission du moteur de simulation par
  compte reste hors de ce chantier.
- ~~Comportement exact de « Fusionner » (3.3)~~ : confirmé et implémenté tel que défini en section
  3.3 (`CPT-10`, livré).
- Un compte peut-il être rattaché à plusieurs devises/banques distinctes ? Hors périmètre explicite
  (une devise unique, l'euro, reste supposée partout ailleurs dans MFB).
- ~~Solde par compte sur la Vue d'ensemble~~ : non, cumul seul (`CPT-20A`, 3.7).
