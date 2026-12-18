# 32 — Backlog : reprise des écrans selon la charte graphique UI (document 31)

Statut : 🟢 terminé

## 1. Pourquoi ce document

`31-charte-graphique-ui.md` fixe les règles (tokens, composants partagés, grilles de décision)
mais ne modifie aucun écran — il annonce explicitement en §15 un « chantier séquencé en patchs
indépendants dans un backlog dédié ». Ce document est ce backlog. Convention d'identifiants :
`UI-nn`.

Périmètre inchangé par rapport au document 31 : exclusivement le front-end `view/` (vanilla JS +
React, sans build) du dépôt `MyFamilyBudget`. Aucun des 11 dépôts satellites (`myfamilybudget-
domain-*`) n'est concerné par ce chantier — ils n'exposent aucun code front-end.

## 2. Principes retenus (à ne pas rouvrir sans en discuter)

- **Trois phases strictement séquentielles** : (1) un socle commun purement additif — aucune vue
  existante n'est modifiée dans son contenu, seulement de nouveaux fichiers/exports et un montage
  neutre —, (2) un patch par écran ou, quand l'écran a des onglets internes (`Analyse`,
  `Settings`), par onglet, consommant ce socle, (3) un nettoyage final du commun une fois tous les
  écrans repris. La phase 2 ne peut démarrer qu'une fois la phase 1 intégrée ; la phase 3 ne peut
  démarrer qu'une fois la phase 2 intégrée en totalité.
- **Un patch de phase 2 ne touche qu'un seul fichier de vue** (`view/js/views/xxx-view.js` ou,
  pour un onglet, le bloc correspondant à ce seul onglet dans ce fichier) **plus, le cas échéant,
  les fichiers composants qui ne sont consommés que par cet écran ou cet onglet** (ex.
  `charges-panel.js` pour Cashflow, `loans-panel.js`/`rate-suggestion.js` pour Patrimoine,
  `objectif-card.js`/`tresorerie-header.js` pour l'onglet Analyse/Objectifs,
  `loan-advice-panel.js` pour l'onglet Analyse/Fiscal) **plus, si nécessaire, le fichier HTML de
  cet écran**. Un fichier consommé par plusieurs écrans (`help-modal.js`, `sync-status-panel.js`,
  `update-banner.js`, `ui-base.js`, `tokens.js`, `overlays.js`, `components.css`) reste du commun :
  il n'est jamais touché par un patch de phase 2, seulement par la phase 1 ou la phase 3.
- **Cas particulier Settings et Analyse (onglets dans un seul fichier)** : les patchs d'onglet
  d'un même écran peuvent être *préparés* en parallèle par des agents différents, mais ne peuvent
  être *appliqués/intégrés* que les uns après les autres (même pratique que l'empilement déjà en
  place sur ce dépôt pour les silos, voir `back/doc/architecture/21-plan-silotage.md`) — chaque
  patch d'onglet s'empile sur le dernier état intégré du fichier, en particulier après le patch de
  barre d'onglets (`UI-18-0`/`UI-19-0`) qui doit être intégré en premier.
- **Les rapports imprimables** (`amortization-report.js`, `patrimoine-report.js`) sont traités à
  part (`UI-20`/`UI-21`) : ce sont des documents HTML autonomes (§9 du document 31), sans aucun
  composant partagé ni dépendance sur la phase 1 au-delà des tokens de couleur déjà existants.
- **Aucune nouvelle valeur en dur.** Un patch de phase 2 qui aurait besoin d'un rayon, d'une
  ombre, d'un z-index, d'une largeur, d'un flou, d'une police, d'une taille, d'un poids ou d'un
  interlignage absent des tokens livrés en phase 1 ne l'invente pas localement : c'est un impact
  sur le commun, à noter dans le journal du §4 plutôt qu'à contourner.
- **Un seul dépôt concerné** (`MyFamilyBudget`) : la colonne « Dépôt » du tableau ci-dessous est
  répétitive par construction, elle est conservée pour lever toute ambiguïté patch par patch.
- Règle de livraison identique aux autres chantiers de ce dépôt : patch directement applicable sur
  le dernier état de `main`, fins de ligne LF, annonce du numéro de patch avant le fichier `.patch`
  — sans commentaire superflu, sauf blocage.

## 3. Backlog

### Phase 1 — Socle commun additif

| ID | Patch | Fichier(s) principal(aux) | Dépôt | Dépend de | Bloque | Statut |
|---|---|---|---|---|---|---|
| UI-00 | Ce document (principes, numérotation, règle du journal d'impacts §4) | `back/doc/architecture/32-backlog-charte-graphique-ui.md` + entrée dans le sommaire de `README.md` | MyFamilyBudget | 31-charte-graphique-ui.md | UI-01 à UI-99 | Fait |
| UI-01 | `tokens.js`/`variables.css` : ajout de `radius`, `shadow`, `z`, `overlay`, `drawerWidth`, `modalWidth`, `duration`, `space`, `controlState`, `toast`, `chartCategorical`, `fontFamily`, `fontSize`, `fontWeight`, `lineHeight` (§3.1 à §3.4) ; alignement des fallbacks `--radius-md` divergents (`components.css:41/72/89`) sur le token | `view/js/tokens.js`, `view/css/variables.css` | MyFamilyBudget | UI-00 | UI-02, UI-03, UI-05, UI-20, UI-21 | Fait |
| UI-02 | Nouveau fichier de composants overlay partagés, additif pur (pas encore consommé par une vue) : `Modal`, `Drawer`, `ConfirmDialog`, `ToastProvider`/`useToast` (implémentation de référence reprise de `pending-view.js:1397-1452`), `Popover` (gabarit repris de `pointage-view.js:1229`), `Banner` (§4, §7, §8) | `view/js/components/overlays.js` (nouveau) | MyFamilyBudget | UI-01 | UI-04 | Fait |
| UI-03 | Extension additive de `ui-base.js` : `Button` (§10, base reprise de `loan-advice-panel.js:252`), `Toggle` (§11.1, généralisation du `Switch` de `charges-panel.js:87`), `ProgressBar` (§11.2), `LoadingState`/`EmptyState` (§12.3), `TabBar` (§12.4) | `view/js/components/ui-base.js` | MyFamilyBudget | UI-01 | UI-04 | Fait |
| UI-04 | Montage neutre du socle : balises `<script>` de `overlays.js`/`ui-base.js` étendu ajoutées aux 10 pages HTML ; montage de `ToastProvider` au point d'entrée commun à toutes les pages (`app-layout.js`) — aucune vue existante n'est modifiée dans son propre contenu | `view/*.html`, `view/js/components/app-layout.js` | MyFamilyBudget | UI-02, UI-03 | UI-10 à UI-19-9, UI-22 | Fait |
| UI-05 | `help-modal.js` : couleur en dur `#EFEAE0` → `C.panelAlt` (§12.2) — isolé, sans dépendance sur UI-02/UI-03 | `view/js/components/help-modal.js` | MyFamilyBudget | UI-01 | UI-99 | Fait |

### Phase 2 — Reprise écran par écran

| ID | Patch | Fichier(s) principal(aux) | Dépôt | Dépend de | Bloque | Statut |
|---|---|---|---|---|---|---|
| UI-10 | Overview : jauge locale → `ProgressBar`, `<table>` brut → `EditableTable` lecture seule, absence éventuelle de `LoadingState`/`EmptyState`, boutons inline → `Button` | `view/js/views/overview-view.js`, `view/overview.html` | MyFamilyBudget | UI-04 | UI-99 | Fait |
| UI-11 | Cashflow : `charges-panel.js` (consommé uniquement ici) — `Switch` local → `Toggle`, largeurs/espacements/boutons en dur → tokens/`Button` | `view/js/views/cashflow-view.js`, `view/js/components/charges-panel.js` | MyFamilyBudget | UI-04 | UI-99 | Fait |
| UI-12 | Import : `window.confirm`/`window.alert` → `ConfirmDialog`/`useToast`, 9 largeurs de modale différentes → `modalWidth`, généralisation du réflexe `maxWidth: '92vw'`/`emptyLabel` déjà présent | `view/js/views/import-view.js` | MyFamilyBudget | UI-04 | UI-99 | Fait |
| UI-13 | Impôts : `window.confirm` → `ConfirmDialog`, `LoadingState` (motif déjà correct, à aligner sur le composant commun), boutons inline → `Button` | `view/js/views/impots-view.js` | MyFamilyBudget | UI-04 | UI-99 | Fait |
| UI-14 | Patrimoine : `loans-panel.js`/`rate-suggestion.js` (consommés uniquement ici) — 2×`window.confirm` + 2×`window.alert` → `ConfirmDialog`/`useToast`, `blur(2px)` → `overlay.blur` (3px, §3.2), tiroir 560px → `drawerWidth.md`, `FieldHint` déjà en place (référence à conserver) | `view/js/views/patrimoine-view.js`, `view/js/components/loans-panel.js`, `view/js/components/rate-suggestion.js` | MyFamilyBudget | UI-04 | UI-20, UI-99 | Fait |
| UI-15 | Opérations en cours (Pending) : migration de l'implémentation de référence du toast (déjà reprise telle quelle en `UI-02`) — suppression du code local, bascule sur `useToast()` ; 2×`window.alert` restants, 9 largeurs de modale → `modalWidth` | `view/js/views/pending-view.js` | MyFamilyBudget | UI-04 | UI-99 | Fait |
| UI-16 | Pointage : panneau flottant (gabarit déjà repris en `UI-02`) → `Popover` commun, absence de `LoadingState`, `<table>` brut → `EditableTable` lecture seule | `view/js/views/pointage-view.js` | MyFamilyBudget | UI-04 | UI-99 | Fait |
| UI-17 | Retraite : `LoadingState` (motif déjà correct, à aligner sur le composant commun) | `view/js/views/retraite-view.js` | MyFamilyBudget | UI-04 | UI-99 | Fait |
| UI-18-0 | Settings : barre d'onglets → `TabBar` commun (remplace `TAB_STYLE`, `settings-view.js:684`) — **à intégrer avant tout patch d'onglet Settings** | `view/js/views/settings-view.js` (en-tête de navigation uniquement) | MyFamilyBudget | UI-04 | UI-18-1, UI-18-2, UI-18-3 | Fait |
| UI-18-1 | Settings — onglet « ⚙️ Général » | `view/js/views/settings-view.js` (bloc `activeTab === "general"`) | MyFamilyBudget | UI-18-0 | UI-99 | Fait |
| UI-18-2 | Settings — onglet « 🔔 Notifications » : cases à cocher booléennes (dont `sweepEnabled`, ligne ~1034) → `Toggle` | `view/js/views/settings-view.js` (bloc `activeTab === "notifications"`) | MyFamilyBudget | UI-18-0 | UI-99 | Fait |
| UI-18-3 | Settings — onglet « 🏦 Connexion bancaire » | `view/js/views/settings-view.js` (composant `BankConnectionTab`) | MyFamilyBudget | UI-18-0 | UI-99 | Fait |
| UI-19-0 | Analyse : barre d'onglets → `TabBar` commun (remplace `TAB_STYLE`, `analyse-view.js:1151`) — **à intégrer avant tout patch d'onglet Analyse** | `view/js/views/analyse-view.js` (en-tête de navigation uniquement) | MyFamilyBudget | UI-04 | UI-19-1 à UI-19-9 | Fait |
| UI-19-1 | Analyse — onglet « 📊 Vue Générale » | `view/js/views/analyse-view.js` (bloc `activeTab === "overview"`) | MyFamilyBudget | UI-19-0 | UI-99 | Fait |
| UI-19-2 | Analyse — onglet « 🎯 Atterrissage du Mois » | `view/js/views/analyse-view.js` (bloc `activeTab === "landing"`) | MyFamilyBudget | UI-19-0 | UI-99 | Fait |
| UI-19-3 | Analyse — onglet « 📅 Historique Mensuel » | `view/js/views/analyse-view.js` (bloc `activeTab === "monthly"`) | MyFamilyBudget | UI-19-0 | UI-99 | Fait |
| UI-19-4 | Analyse — onglet « 📉 Dérives par Ligne » | `view/js/views/analyse-view.js` (bloc `activeTab === "drift"`) | MyFamilyBudget | UI-19-0 | UI-99 | Fait |
| UI-19-5 | Analyse — onglet « 🩺 Diagnostic » | `view/js/views/analyse-view.js` (bloc `activeTab === "diagnostic"`) | MyFamilyBudget | UI-19-0 | UI-99 | Fait |
| UI-19-6 | Analyse — onglet « 🎯 Objectifs » : `objectif-card.js`/`ObjectifsPanel`, `tresorerie-header.js` (consommés ici) — jauge bicolore (`objectif-card.js:128`) → `ProgressBar` à segments | `view/js/views/analyse-view.js` (bloc `activeTab === "objectifs"`), `view/js/components/objectif-card.js`, `view/js/components/tresorerie-header.js` | MyFamilyBudget | UI-19-0 | UI-99 | Fait |
| UI-19-7 | Analyse — onglet « 💼 Fiscal & Prêts » : `loan-advice-panel.js` (consommé ici) | `view/js/views/analyse-view.js` (bloc `activeTab === "fiscal"`), `view/js/components/loan-advice-panel.js` | MyFamilyBudget | UI-19-0 | UI-99 | Fait |
| UI-19-8 | Analyse — onglet « 📦 Provisions » | `view/js/views/analyse-view.js` (bloc `activeTab === "provisions"`, `PeriodicProvisionsMatrixSection`) | MyFamilyBudget | UI-19-0 | UI-99 | Fait |
| UI-19-9 | Analyse — onglet « 🔎 Filtre Personnalisé » | `view/js/views/analyse-view.js` (bloc `activeTab === "custom"`) | MyFamilyBudget | UI-19-0 | UI-99 | Fait |
| UI-20 | Rapport imprimable Amortissement : palette propre (12 couleurs) → nuances dérivées des tokens §3.1 (§9) ; `window.alert` conservé uniquement pour le cas « pop-up bloquée » | `view/js/components/amortization-report.js` | MyFamilyBudget | UI-01 | UI-99 | Fait |
| UI-21 | Rapport imprimable Patrimoine : même traitement que UI-20 (§9) | `view/js/components/patrimoine-report.js` | MyFamilyBudget | UI-01 | UI-99 | Fait |
| UI-22 | Bandeau système : fusion de `update-banner.js` et du bandeau résumé de `sync-status-panel.js` en un seul `Banner` commun (§8.3) ; migration du tiroir de détail de `sync-status-panel.js` (720px) vers `Drawer` commun | `view/js/components/update-banner.js`, `view/js/components/sync-status-panel.js`, `view/*.html` | MyFamilyBudget | UI-02 | UI-99 | Fait |

### Phase 3 — Nettoyage du commun

| ID | Patch | Fichier(s) principal(aux) | Dépôt | Dépend de | Bloque | Statut |
|---|---|---|---|---|---|---|
| UI-99 | Nettoyage du commun, piloté par le journal du §4 : suppression de la classe CSS `.nav-tab-btn` devenue morte (`components.css:196`) une fois `TabBar` en place partout, suppression de toute implémentation locale devenue orpheline (ancien `Switch` de `charges-panel.js`, anciens `TAB_STYLE`, ancien toast local de `pending-view.js`, `update-banner.js` si non déjà supprimé par UI-22), vérification qu'aucun `window.alert`/`window.confirm` ne subsiste hors des deux rapports imprimables (exception §9) | `view/css/components.css` + tout fichier listé dans le journal du §4 | MyFamilyBudget | tous les items ci-dessus | — | Fait |

## 4. Journal des impacts sur le commun

**Règle à suivre par tout agent livrant un patch de phase 2 ou `UI-22`** : avant de livrer son
patch, ajouter une ligne à ce tableau — même « Aucun impact » — décrivant ce que son patch a
constaté ou nécessité sur un fichier du commun (phase 1). Ce journal est l'entrée principale de
`UI-99` : l'agent qui le traite ne doit pas redécouvrir seul ce qui reste à retirer ou à corriger,
il consomme ce tableau.

| Patch | Fichier commun concerné | Nature de l'impact (suppression envisageable / modification nécessaire / aucun) | Statut |
|---|---|---|---|
| UI-10 | `view/js/components/ui-base.js` | Extension de `EditableTable` pour le mode `readonly` (`type: "readonly"`, `render`, `color`, `onSort`, `emptyMessage`, `maxHeight`) sans colonne d'action vide ; `ProgressBar` et `EmptyState` consommés | Intégré |
| UI-11 | `view/js/components/ui-base.js`, `view/js/components/overlays.js` | Suppression du `Switch` local de `charges-panel.js` au profit de `Toggle` ; remplacement de l'overlay fixe par `Drawer` | Intégré |
| UI-12 | `view/js/components/overlays.js`, `view/js/components/ui-base.js` | Remplacement des `window.confirm` et modales inline par `ConfirmDialog` et `Modal` (`modalWidth.lg`) | Intégré |
| UI-13 | `view/js/components/overlays.js`, `view/js/components/ui-base.js` | Remplacement de `window.confirm` et de l'état de chargement par `ConfirmDialog`, `LoadingState` et `Button` | Intégré |
| UI-14 | `view/js/components/overlays.js`, `view/js/components/ui-base.js` | Remplacement de 2×`window.confirm`, 3×`window.alert`, tiroirs et modales par `ConfirmDialog`, `useToast`, `Drawer` (`drawerWidth.md`) et `Modal` | Intégré |
| UI-15 | `view/js/components/overlays.js` | Suppression du toast local dans `pending-view.js` au profit de `useToast()`, remplacement de `alert`/`window.confirm` et alignement des 7 modales sur `modalWidth` | Intégré |
| UI-16 | `view/js/components/overlays.js`, `view/js/components/ui-base.js` | Remplacement du panneau flottant par `Popover`, ajout de `LoadingState`, migration du tableau brut vers `EditableTable` (`readonly`) et `Modal` | Intégré |
| UI-17 | `view/js/components/ui-base.js` | Alignement de l'indicateur de chargement sur `LoadingState` | Intégré |
| UI-18-0..3 | `view/js/components/ui-base.js` | Suppression de `TAB_STYLE` au profit de `TabBar` ; remplacement des 8 cases à cocher booléennes par `Toggle` ; ajout de `LoadingState` | Intégré |
| UI-19-0..9 | `view/js/components/ui-base.js`, `view/js/components/overlays.js` | Suppression de `TAB_STYLE` et du `Button` local de `loan-advice-panel.js` ; bascule sur `TabBar`, `ProgressBar` (dont segments), `Drawer`, `ConfirmDialog` et `Button` | Intégré |
| UI-20 / UI-21 | `view/js/tokens.js` | Alignement des 12 couleurs d'`amortization-report.js` sur les nuances des tokens §3.1 ; `patrimoine-report.js` déjà conforme ; `window.alert` conservé uniquement pour les rapports imprimables | Intégré |
| UI-22 | `view/js/components/overlays.js`, `view/js/components/ui-base.js` | Migration d'`update-banner.js` et de `SyncStatusBanner` vers `Banner` commun, et de `SyncReviewModal` vers `Drawer` (`size="lg"`), `EmptyState` et `Button` | Intégré |
| UI-99 | `view/css/components.css`, `view/js/data-store.js`, `view/js/components/app-layout.js` | Suppression de `.nav-tab-btn` devenu mort ; suppression de `alert`/`window.confirm` dans `data-store.js` au profit de `ConfirmDialog` dans `app-layout.js` | Intégré |

## 5. Ordre conseillé

Chemin critique de la phase 1 : `UI-01` → `UI-02` et `UI-03` (parallélisables) → `UI-04`. `UI-05`
ne dépend que de `UI-01` et peut être traité à tout moment après lui, en parallèle du reste.

Une fois `UI-04` intégré, tous les patchs de phase 2 sont parallélisables entre eux **sauf** :
`UI-18-1`/`UI-18-2`/`UI-18-3` qui s'empilent après `UI-18-0` (et entre eux dans l'ordre choisi par
les agents, car même fichier), et `UI-19-1` à `UI-19-9` qui s'empilent après `UI-19-0` (et entre
eux dans l'ordre choisi, même contrainte). `UI-20` et `UI-21` ne dépendent que de `UI-01` : ils
peuvent être traités dès la fin de la phase 1, sans attendre `UI-04`. `UI-22` ne dépend que de
`UI-02`, de même.

`UI-99` ne peut démarrer qu'une fois *tous* les items ci-dessus livrés et intégrés — c'est la
seule étape strictement finale du chantier.

## 6. Points ouverts

- Fusion éventuelle de deux onglets voisins d'Analyse en un seul patch si leur diff s'avère
  trivial une fois l'un des deux traité (ex. deux onglets partageant beaucoup de code) : laissé à
  l'appréciation de l'agent, à signaler explicitement dans le journal du §4 s'il fusionne deux ID.
- Le nom et la signature exacts de `TabBar` (props, forme des items) doivent rester strictement
  identiques entre `UI-18-0` et `UI-19-0` pour ne pas produire deux implémentations concurrentes
  si les deux patchs sont préparés en parallèle par des agents différents avant intégration : le
  premier intégré fixe l'API, l'autre s'y aligne avant de livrer son propre patch.
- Fusion possible de `UI-20` et `UI-21` en un seul patch si le mapping de palette (ancienne
  couleur → nuance de token) s'avère identique dans les deux fichiers — à apprécier par l'agent
  qui prend le premier des deux.
