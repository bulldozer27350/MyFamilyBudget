# 35 — Backlog : gestion de plusieurs comptes courants

Statut : 🟡 à valider.

Convention d'identifiants : `CPT-nn`.

## 1. Pourquoi ce document

Aujourd'hui, MyFamilyBudget (MFB) ne connaît qu'un seul compte courant implicite :

- la Trésorerie (`myfamilybudget-domain-treasury`) persiste un unique solde de départ
  (`CashflowSettingsEntity.startBalance`), documenté comme « singleton fonctionnel : une seule
  ligne » ;
- le Banque/Pointage (`myfamilybudget-domain-bank-pointage`) stocke chaque transaction
  (`BankTransactionEntity`) sans aucune colonne de compte (id, date, libellé, type, montant,
  catégorie — rien d'autre), alors même que le connecteur Enable Banking sait déjà interroger
  *plusieurs* comptes réels (`MYFAMILYBUDGET_ENABLE_BANKING_ACCOUNTS` =
  `libellé|uid;libellé|uid;...`, voir `EnableBankingAccounts`) : leurs transactions sont
  aujourd'hui fusionnées dans un seul pool, sans étiquette d'origine.

Le document `30-backlog-enable-banking-integration-mfb.md` posait explicitement, comme contrainte
transverse à l'application entière au moment de sa rédaction : « Une seule application, un seul
compte courant [...] D'éventuels travaux futurs sur le multi-comptes sont hors périmètre ici. »
**Ce document 35 est ce travail futur.** Il ne revient pas sur le périmètre du document 30 (flux
de connexion/consentement Enable Banking, inchangé) : il ajoute la dimension « compte » là où
elle manque, pour permettre à un même foyer de suivre plusieurs comptes courants réels dans MFB.

## 2. Règle de livraison Git pour ce chantier (impérative)

Ce chantier touche plusieurs dépôts en profondeur et modifie des données bancaires réelles chez
des utilisateurs en production. Pour pouvoir annuler proprement tout ou partie du chantier si le
comportement obtenu ne convient pas, sans jamais déstabiliser `main` :

- **Nom de branche imposé, strictement identique dans chaque dépôt concerné** (section 4) :

  ```
  feature/comptes-courants-multiples
  ```

- Cette branche est créée à partir du dernier commit de `main` dans chaque dépôt concerné, **avant
  le premier patch `CPT-nn`** livré sur ce dépôt. Si elle n'existe pas encore au moment de recevoir
  un patch, la créer d'abord (`git checkout -b feature/comptes-courants-multiples`), puis appliquer
  le patch dessus.
- **Tous les patchs `CPT-nn` de ce chantier, sur tous les dépôts listés en section 4, s'appliquent
  sur cette branche — jamais directement sur `main`.** Chaque patch livré pour ce chantier le
  rappellera explicitement.
- Comme pour tous les autres chantiers en cours : chaque patch s'applique sur le dernier état
  connu de `feature/comptes-courants-multiples` (pas de rebase, pas de réécriture d'historique de
  cette branche une fois un patch intégré).
- `main` reste intouché et donc parfaitement stable/déployable pendant toute la durée du chantier,
  dans chaque dépôt concerné.
- Avant toute fusion : validation fonctionnelle complète (CI verte + vérification manuelle des
  écrans/flux impactés, en particulier l'import bancaire et le pointage).
- **Dernier commit du chantier, dans chaque dépôt concerné : un commit de fusion de cette branche
  vers `main`**, explicitement une fusion à trois points (`--no-ff`), jamais un squash ni un
  fast-forward :

  ```
  git checkout main
  git merge --no-ff feature/comptes-courants-multiples
  ```

  Message de ce commit, suivant Conventional Commits :

  ```
  feat(comptes-courants): fusion de la branche feature/comptes-courants-multiples
  ```

  (adapter le `scope` par dépôt si besoin, par exemple `feat(bank-pointage): ...` sur
  `myfamilybudget-domain-bank-pointage`).

- **Retour arrière en un seul geste, après fusion**, si le comportement ne convient pas ou doit
  être annulé, sans toucher à la branche ni à son historique de patchs :

  ```
  git revert -m 1 <sha-du-commit-de-fusion>
  ```

  C'est précisément la raison d'être d'un commit de fusion unique plutôt que d'un historique de
  patchs appliqués directement sur `main` : un seul `revert` suffit à annuler l'intégralité du
  chantier sur un dépôt donné.
- **Abandon avant fusion** (si le chantier est arrêté en cours de route) : un seul geste par
  dépôt concerné suffit également, `main` n'ayant jamais bougé :

  ```
  git branch -D feature/comptes-courants-multiples
  ```

## 3. Décisions actées (ne pas rouvrir sans en discuter)

- Approche additive, en paliers de risque croissant — reprise du schéma qui a déjà fonctionné sur
  la migration relationnelle du Banque/Pointage (voir `18-backlog-persistance-patchs.md` et le
  journal de ce chantier) : nouvelle table d'abord (sans impact), backfill ensuite (testé), bascule
  des lectures en dernier, aucune suppression de l'existant avant période de confiance.
- **Aucune perte de données tolérée** : toute migration doit être réversible/vérifiable avant
  suppression d'un ancien chemin de lecture/écriture — pas de reset, pas de reprise manuelle
  demandée à l'utilisateur.
- Un compte n'est jamais supprimé physiquement tant qu'il porte de l'historique : archivage
  (masqué des écrans actifs) plutôt que suppression — détail technique à trancher en `CPT-03`.
- La Trésorerie reste, dans un premier temps, un solde **agrégé** (somme des comptes actifs) en
  lecture seule pour la simulation ; le moteur de projection (`DefaultTresorerieCalculationService`)
  n'est pas scindé par compte dans ce chantier (voir point ouvert `CPT-10`, section 5).

## 4. Dépôts concernés

| Dépôt | Rôle dans ce chantier |
|---|---|
| `myfamilybudget-domain-bank-pointage` | Porteur du concept `Account` (table, port, store) et du rattachement des transactions/opérations en attente/rapprochements à un compte. |
| `myfamilybudget-domain-treasury` | Lecture agrégée du solde par compte pour la simulation (`CPT-10`) ; aucune scission du moteur dans ce chantier. |
| `MyFamilyBudget` | API REST/OpenAPI (`openapi/domains/banque-import.yaml`), vues Import bancaire et Pointage (`view/js/views/*`), ce document. |

Hors périmètre à ce stade (aucun ne modélise de solde de compte courant aujourd'hui) :
`wealth`, `credit`, `tax`, `retirement`, `goals`, `notifications`, `market`, `settings`,
`analysis`. À réévaluer seulement si un besoin concret apparaît une fois ce chantier validé.

## 5. Backlog `CPT-nn`

| Id | Dépôt | Lot | Contenu | Statut |
|---|---|---|---|---|
| CPT-01 | bank-pointage | A | Changelog Liquibase additif : table `account` (id, label, archivé), vide, aucune consommation. | 🟡 |
| CPT-02 | bank-pointage | A | Colonne `account_id` nullable sur `bank_transaction`, `bank_pending_operation`, `bank_matching_link_tx` ; changeSet de backfill créant un compte « Compte principal » et y rattachant toutes les lignes existantes si au moins une transaction est déjà présente. | 🟡 |
| CPT-03 | bank-pointage | B | Port `AccountStore` (CRUD + archivage), implémentation JPA, aucun appelant hors tests. | 🟡 |
| CPT-04 | MyFamilyBudget | B | Endpoints REST + OpenAPI pour la gestion des comptes ; écran de gestion (créer/nommer/archiver un compte), par exemple dans Paramètres > Connexion bancaire. | 🟡 |
| CPT-05 | bank-pointage | C | Rattachement effectif de chaque transaction importée (manuelle et Enable Banking) au compte choisi ; mapping `uid` Enable Banking ↔ compte MFB (chaque entrée de `_ACCOUNTS` pointe désormais vers un compte MFB au lieu d'alimenter le pool unique). | 🟡 |
| CPT-06 | MyFamilyBudget | C | Vues Import bancaire et Pointage filtrables/groupables par compte ; sélection du compte à l'import manuel. | 🟡 |
| CPT-10 | treasury | D | Décision + implémentation du solde agrégé par compte en lecture seule pour la simulation (voir point ouvert, section 6) ; aucune modification du contrat `TresorerieSettingsReader` côté moteur de calcul. | 🟡 |
| CPT-99 | tous | — | Nettoyage final, mise à jour des statuts de ce document, préparation du commit de fusion (section 2) dans chaque dépôt concerné. | 🟡 |

## 6. Points ouverts

- **CPT-10 (Trésorerie)** : solde agrégé (retenu par défaut, section 3) vs scission complète du
  moteur de simulation par compte (lignes de cashflow rattachables à un compte). La scission
  complète est volontairement exclue de ce chantier ; à ne reprendre, dans un document dédié, que
  si un besoin réel se confirme après usage du solde agrégé.
- Un compte peut-il être rattaché à plusieurs devises/banques distinctes ? Hors périmètre
  explicite de ce chantier (une devise unique, l'euro, reste supposée partout ailleurs dans MFB).
- Faut-il exposer un solde par compte sur la Vue d'ensemble (`11-domaine-overview.md`) ? À statuer
  au moment de `CPT-06`, sans bloquer les lots A/B.
