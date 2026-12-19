# 33 — Spécification visuelle exhaustive des composants (référentiel unique)

Statut : 🟡 **en attente de validation avant toute reprise du code**

Complète `31-charte-graphique-ui.md` (principes généraux et inventaire initial) en figeant, **cas d'usage par cas d'usage**, l'apparence exacte de chaque élément d'interface réellement présent dans l'application `view/` (sur la base d'un inventaire complet des 10 pages HTML, des vues JS et des composants partagés).

---

## 1. Règle d'or

1. **Zéro redéfinition locale.** Aucune vue ni composant ne définit en dur une couleur, une bordure, un rayon, une police, une taille ou un padding pour un élément couvert par ce document.
2. **Un rôle = une seule apparence dans toute l'application**, qu'il s'agisse d'`Import`, `Pending`, `Pointage`, `Analyse`, `Settings`, `Patrimoine`, `Trésorerie`, `Impôts`, `Retraite`, `Overview` ou de la fenêtre d'aide.
3. **Si un cas d'usage réel manque**, on l'ajoute d'abord à ce document, puis au socle commun (`tokens.js` / `ui-base.js` / `overlays.js`), puis on l'utilise dans la vue. On ne bricole jamais un style local en attendant.

---

## 2. Palette de couleurs autorisée

Aucune couleur hexadécimale en dehors de `view/js/tokens.js` (et son miroir `view/css/variables.css`) n'est autorisée dans l'interface interactive.

| Rôle sémantique | Token principal | Token doux (fond) | Hex principal / doux | Usages |
|---|---|---|---|---|
| **Primaire / Positif / Validé** | `pine` | `pineSoft` | `#2F5D50` / `#E3ECE8` | Action principale, ajout, validation, succès, solde positif |
| **Destructif / Erreur / Retard** | `brick` | `brickSoft` | `#A8503C` / `#F4E4DF` | Suppression, erreur, alerte critique, retard, solde négatif |
| **Attention / Estimé / En attente** | `gold` | `goldSoft` | `#93802E` / `#F0EAD3` | Avertissement non bloquant, reliquat, donnée estimée ou non rapprochée |
| **Information / Système / Neutre fort** | `navy` | `navySoft` | `#28394A` / `#E6ECF2` | Navigation latérale, info neutre, statut encaissé, titre de modale |
| **Texte principal / secondaire** | `ink` | `inkSoft` | `#232A2E` / `#6B7278` | Corps de texte, labels, métadonnées, texte désactivé |
| **Surfaces & séparateurs** | `panel` / `paper` | `panelAlt` / `line` | `#FFFFFF` / `#F6F3EC` / `#EFEAE0` / `#DED6C4` | Cartes, fond de page, en-têtes de tableau, bordures neutres |
| **Texte sur fond plein sombre** | `white` | — | `#FFFFFF` | Texte sur `pine`, `brick`, `navy` |
| **Nuances sidebar (`navy`)** | `navyDark`, `navyLight`, `navyTextMuted`, `navyTextSubtle` | — | `#1E2B38`, `#46586A`, `#9FB0BE`, `#7C8D9B` | Exclusivement dans la barre latérale sombre (`app-layout.js`) |

---

## 3. Typographie, espacements, rayons et ombres

### 3.1 Polices (`fontFamily`)
| Rôle | Token | Police | Usage |
|---|---|---|---|
| **Interface & contrôles** | `sans` | `'Source Sans Pro', 'Helvetica Neue', Arial, sans-serif` | Boutons, labels, tableaux, badges, menus, corps de texte |
| **Titres éditoriaux** | `serif` | `'Newsreader', Georgia, serif` | Titre de page (`h1`), titres de `SectionCard`, titres de `Modal`/`Drawer` |
| **Chiffres & dates** | `mono` | `'IBM Plex Mono', monospace` | Montants (`€`), pourcentages (`%`), dates tabulaires (`JJ/MM/AAAA`), KPI |

### 3.2 Échelle des tailles (`fontSize`) et graisses (`fontWeight`)
| Rôle | Taille | Graisse | Interlignage |
|---|---|---|---|
| **Titre de page (`h1`)** | `24px` (`xl`) | `600` (`medium`) | `1.3` (`tight`) |
| **Titre de section / modale / tiroir** | `16px` (`md`) à `20px` (`lg`) | `600` (`medium`) | `1.3` (`tight`) |
| **Valeur de KPI** | `20px` (`lg`) | `700` (`strong`) | `1.3` (`tight`) |
| **Corps de texte / champ de saisie / onglet** | `13px` (`base`) | `400` (`regular`) | `1.45` (`base`) |
| **Bouton `md` / `sm` / sous-titre** | `12.5px` (`sm`) | `600` (`medium`) | `1.3` (`tight`) |
| **Bouton `xs` / badge / en-tête de tableau / label** | `11px` (`xs`) | `600` (`medium`) | `1.3` (`tight`) |

### 3.3 Rayons (`radius`) et espacements (`space`)
- `radius.sm = 4px` : boutons `xs` en tableau, champs de saisie inline, badges carrés (`pill={false}`).
- `radius.md = 8px` : boutons `sm` et `md`, encarts (`Callout`), bandeaux (`Banner`), notifications (`Toast`), cartes compactes.
- `radius.lg = 12px` : `SectionCard`, `Modal`, `Popover`, cartes KPI.
- `radius.pill = 999px` : boutons de sélection / filtres (`pill={true}`), `Badge` par défaut, `Toggle`, `ProgressBar`.
- `space` : `xs = 4px`, `sm = 8px`, `md = 12px`, `lg = 16px`, `xl = 20px`, `xxl = 24px`.

---

## 4. Boutons — spécification exhaustive par cas d'usage

C'est l'élément le plus dispersé dans l'état actuel (constaté notamment sur **Import** : `+ Ajouter une ligne` sans bordure, `Toutes` bordure verte, `Non catégorisées` bordure beige, `Ventiler` texte bleu marine, `Réappliquer les règles` fond beige, `Choisir un fichier` bordure beige à côté de `Synchroniser mes comptes` bordure verte).

Désormais, **tout bouton de l'application** correspond obligatoirement à l'une des lignes suivantes :

| # | Cas d'usage réel (exemples) | Composant / Props | Fond | Texte | Bordure | Rayon | Padding | Police / Taille / Graisse |
|---|---|---|---|---|---|---|---|---|
| **B1** | **Action principale de page ou de modale** (« Enregistrer », « Valider l'opération », « + Nouvelle opération », « Importer N lignes ») | `Button variant="primary" size="md"` | `pine` | `#FFFFFF` | `1px solid pine` | `8px` (`md`) | `8px 14px` | `sans` / `12.5px` / `600` |
| **B2** | **Action secondaire hors tableau** (« Annuler », « Fermer », « Exporter », « Rapprochement auto », « Importer les prévisions », « Réappliquer les règles », « ← Précédent / Suivant → ») | `Button variant="secondary" size="md"` ou `sm` | `panel` (`#FFFFFF`) | `ink` (`#232A2E`) | `1px solid line` | `8px` (`md`) | `md`: `8px 14px`<br>`sm`: `5px 10px` | `sans` / `12.5px` / `600` |
| **B3** | **Action constructive secondaire / import** (« Synchroniser mes comptes », « Importer encours CB », « Ajouter une sous-ligne », « Revenir au mois en cours ») | `Button variant="pineOutline" size="md"` ou `sm` | `pineSoft` | `pine` | `1px solid pine` | `8px` (`md`) | `md`: `8px 14px`<br>`sm`: `5px 10px` | `sans` / `12.5px` / `600` |
| **B4** | **Bouton de choix de fichier** (`<label>` autour de `<input type="file">`) : « Choisir un fichier CSV ou Excel… », « Choisir le fichier d'encours CB… » | Classe/style partagé `fileButtonStyle` (= **exactement B3**) | `pineSoft` | `pine` | `1px solid pine` | `8px` (`md`) | `8px 14px` | `sans` / `12.5px` / `600` |
| **B5** | **Ajout en bas de tableau ou de liste** (`EditableTable` : `+ Ajouter une ligne`, `loans-panel`, `objectif-card`) | `Button variant="pineOutline" size="sm"` | `pineSoft` | `pine` | `1px solid pine` | `8px` (`md`) | `5px 10px` | `sans` / `12.5px` / `600` |
| **B6** | **Action principale dans une cellule de tableau** (« Pointer », « Associer », « Importer quand même », « Forcer l'import », « Fusionner ») | `Button variant="primary" size="xs"` | `pine` | `#FFFFFF` | `1px solid pine` | `4px` (`sm`) | `3px 8px` | `sans` / `11px` / `600` |
| **B7** | **Action secondaire dans une cellule de tableau** (« Ventiler », « Modifier ventilation », « Modifier », « Reste ») | `Button variant="secondary" size="xs"` | `panel` (`#FFFFFF`) | `ink` (`#232A2E`) | `1px solid line` | `4px` (`sm`) | `3px 8px` | `sans` / `11px` / `600` |
| **B8** | **Action destructive douce** (en tableau ou barre d'outils : « Délier », « Supprimer », « Ignorer / Retirer ») | `Button variant="danger" size="xs"` ou `sm` | `brickSoft` | `brick` | `1px solid brick` | `xs`: `4px`<br>`sm`: `8px` | `xs`: `3px 8px`<br>`sm`: `5px 10px` | `sans` / `xs`: `11px`, `sm`: `12.5px` / `600` |
| **B9** | **Confirmation destructive forte** (uniquement dans `ConfirmDialog` ou écrasement serveur) | `Button variant="dangerSolid" size="md"` | `brick` | `#FFFFFF` | `1px solid brick` | `8px` (`md`) | `8px 14px` | `sans` / `12.5px` / `600` |
| **B10** | **Action d'avertissement** (« Afficher les reliquats », « Revoir les correspondances ») | `Button variant="warning" size="sm"` ou `xs` | `goldSoft` | `gold` | `1px solid gold` | `sm`: `8px`<br>`xs`: `4px` | `sm`: `5px 10px`<br>`xs`: `3px 8px` | `sans` / `sm`: `12.5px`, `xs`: `11px` / `600` |
| **B11** | **Bouton de sélection / filtre (état inactif ↔ actif)** : « Toutes / Non catégorisées / Catégorisées » (`Import`), « Mois / En-cours / Historique » (`Pending`), filtres comptes & `Zoom rapide` (`charts.js`), **onglets-filtres de `help-modal.js`** | `Button variant="secondary" pill size="sm" active={bool}` | Inactif : `panel`<br>Actif : `pineSoft` | Inactif : `ink`<br>Actif : `pine` | Inactif : `1px solid line`<br>Actif : `1px solid pine` | `999px` (`pill`) | `5px 12px` | `sans` / `12.5px`<br>Inactif : `400`, Actif : `600` |
| **B12** | **Bouton discret / lien** (« Cette transaction uniquement », « Masquer le guide », « Réinitialiser » inline) | `Button variant="link" size="sm"` | transparent | `pine` | aucune | `4px` (`sm`) | `4px 6px` | `sans` / `12.5px` / `600` |
| **B13** | **Bouton icône seule** (`✕` supprimer/fermer, `✏️` modifier, `🗑️` supprimer) | `IconBtn` (`danger={bool}`) | transparent (hover : `panelAlt` ou `brickSoft`) | `inkSoft` (ou `brick` si `danger`) | aucune | `6px` | `6px` | `15px` |
| **B14** | **Bouton d'aide contextuelle `?`** (en-têtes de page et de section) | `HelpBadge` | `pineSoft` | `pine` | `1px solid pine` | `50%` (cercle) | `0` (`20px × 20px`) | `sans` / `11px` / `700` |

### 4.1 États interactifs communs à tous les boutons
| État | Règle unique |
|---|---|
| **Survol (`hover`)** | Voile `controlState.hoverOverlay` (`rgba(0,0,0,0.05)`) en `inset box-shadow`, transition `0.15s ease`. |
| **Appui (`active`)** | Voile `controlState.activeOverlay` (`rgba(0,0,0,0.1)`), transition `0.15s ease`. |
| **Désactivé (`disabled`)** | `opacity: 0.5` (`controlState.disabledOpacity`), `cursor: default`, pas d'effet de survol. |
| **Focus clavier** | Contour global `button:focus-visible` (`base.css`), jamais masqué. |

### 4.2 Décision explicite pour les surfaces compactes / particulières
- **Fenêtre d'aide en ligne (`help-modal.js`)** :
  - **Alignée sur la charte** : les boutons de catégorie/onglets du manuel utilisent **B11** (`pill`, `pineSoft` actif / `panel` inactif) ; le bouton de fermeture utilise **B13** (`IconBtn`) ; le bouton « Effacer » la recherche utilise **B12** (`link`) ; les boutons d'action (« Ouvrir », « Voir ») utilisent **B2/B3** (`sm`).
  - **Seule dérogation** : le **lecteur vidéo plein écran** (fond `#000`) et sa barre de chapitres sombre conservent un thème sombre dédié (`#FFFFFF` / `#C5D0D8` sur `#000` / `navyDark`) pour la lisibilité vidéo.
- **Barre latérale de navigation (`app-layout.js`)** : surface sombre `navy` (`#28394A`), donc les entrées de menu et actions latérales (Export/Import JSON, Réinitialiser) conservent leur style dédié sombre (`navyTextMuted` / `#FFFFFF` sur fond transparent / `navyLight`).
- **Graphiques interactifs (`charts.js`)** : les 12 boutons (filtres de courbes et zoom rapide `Tout`, `10 ans`, `5 ans`, `1 an`) passent tous en **B11** (`pill`, `xs` pour rester compacts au-dessus du graphique).

---

## 5. Badges et pastilles de statut (`Badge`)

Tout statut ou étiquette compacte utilise `Badge` :

| Variante | Fond | Texte | Bordure | Usage type |
|---|---|---|---|---|
| `neutral` | `panelAlt` | `inkSoft` | `1px solid line` | Compteur neutre, type « Autre » |
| `success` | `pineSoft` | `pine` | `1px solid pine` | Validé, Ventilée (`N`), Virement, Règle active |
| `warning` | `goldSoft` | `gold` | `1px solid gold` | En circulation, Estimé, Prélèvement, Charge modifiée |
| `danger` | `brickSoft` | `brick` | `1px solid brick` | Terme dépassé, Retard, Charge supprimée |
| `info` | `navySoft` | `navy` | `1px solid navy` | Encaissé, Chèque, Origine trésorerie, Euros constants |
| `solidSuccess` / `solidDanger` | `pine` / `brick` | `#FFFFFF` | identique au fond | Mise en avant exceptionnelle (1 par écran max) |

- **Dans un tableau** : `size="xs"` (`fontSize: 11px`, `padding: 2px 8px`).
- **Dans une carte ou un en-tête** : `size="sm"` (`fontSize: 12.5px`, `padding: 3px 10px`).
- **Forme** : `pill={true}` (`999px`) pour les statuts ; `pill={false}` (`4px`) pour les étiquettes techniques (`✂ Ventilée (2)`, `SAISIE MANUELLE`).

---

## 6. Champs de saisie, listes déroulantes et bascules

| Contexte | Fond | Bordure | Rayon | Padding | Police / Taille |
|---|---|---|---|---|---|
| **Dans une cellule d'`EditableTable`** | `transparent` | aucune au repos (focus : anneau `pine`) | `4px` | `6px 4px` | `sans` (`mono` si montant/taux) / `13px` |
| **Dans un formulaire (`Modal`, `Drawer`, `Settings`)** | `panel` (`#FFFFFF`) | `1px solid line` | `4px` (`sm`) | `7px 10px` | `sans` (`mono` si montant/taux) / `13px` |
| **Dans une barre de filtres (au-dessus d'un tableau)** | `panel` (`#FFFFFF`) | `1px solid line` | `4px` (`sm`) | `5px 8px` | `sans` / `12.5px` |
| **Catégorie non renseignée (`Import`)** | `goldSoft` | `1px solid gold` | `4px` (`sm`) | `4px 6px` | `sans` / `12.5px` |
| **Réglage booléen on/off** | Composant `Toggle` (`44×24`, `pine` actif / `line` inactif) | aucune | `999px` | `0` | label `13px` `ink` |
| **Aide de champ** | Composant `FieldHint` (`ⓘ` circulaire) | `1px solid line` | `50%` | `0` | panneau dépliable `panelAlt` `11.5px` |

---

## 7. Tableaux (`EditableTable` et tableaux de consultation)

- **Conteneur** : `border: 1px solid line`, `borderRadius: 8px` (`radius.md`), `overflow: auto` (et `maxHeight` si > 15 lignes).
- **En-tête (`thead th`)** : fond `panelAlt`, texte `inkSoft`, `11px` (`xs`), `textTransform: uppercase`, `letterSpacing: 0.4px`, `padding: 8px 10px`, `borderBottom: 1px solid line`, sticky si scrollable.
- **Cellules (`tbody td`)** : `padding: 8px 10px`, `fontSize: 13px` (`12.5px` dans les tables très denses à 8+ colonnes), `borderBottom: 1px solid line`, `verticalAlign: middle`.
- **Alignements** : texte à gauche, dates/statuts centrés, montants/taux à droite en `mono`.
- **Colonne Actions** : alignée droite/centre, boutons **B6/B7/B8** (`xs`) ou **B13** (`IconBtn`).
- **Bouton d'ajout en bas de table** : toujours **B5** (`Button variant="pineOutline" size="sm"`).
- **Pagination** : centrée sous le tableau, `← Précédent` (**B2 `sm`**) · `Page X / Y` (`12.5px inkSoft`) · `Suivant →` (**B2 `sm`**).

---

## 8. Cartes, KPI et tuiles

- **`SectionCard`** : fond `panel`, `border: 1px solid line`, `borderRadius: 12px` (`radius.lg`), `marginBottom: 20px`, en-tête `padding: 16px 20px` + `borderBottom: 1px solid line`, corps `padding: 16px 20px`.
- **`KPI`** : fond `panel`, `border: 1px solid line`, `borderRadius: 12px`, `padding: 16px 18px`, label `11px uppercase inkSoft`, valeur `20px mono 700`.
- **KPI de synthèse coloré** (ex. Solde réellement disponible dans `Pending`) : même géométrie, fond et bordure tirés exclusivement de `pineSoft/pine`, `goldSoft/gold` ou `brickSoft/brick`.
- **Tuile d'entité** (`loans-panel`, `objectif-card`) : fond `panel`, `border: 1px solid line`, `borderRadius: 12px`, survol discret `panelAlt`, actions par tiroir (`Drawer`).

---

## 9. Encarts, bandeaux, notifications et overlays

| Composant | Rôle unique | Fond / Bordure |
|---|---|---|
| **`Callout`** | Encart dans le corps d'une page ou d'une modale (info, succès, avertissement, erreur) | `navySoft/navy`, `pineSoft/pine`, `goldSoft/gold`, `brickSoft/brick` + liseré gauche `4px` |
| **`Banner`** | Bandeau système en haut de la zone de contenu (`UpdateAvailableBanner`, `SyncStatusBanner`, accueil vidéo) | Idem `Banner` (`overlays.js`), pleine largeur, dismissible si non critique |
| **`Toast`** | Retour transitoire unique en bas à droite (6 s) | Fond plein `navy`/`pine`/`gold`/`brick`, texte `#FFFFFF` |
| **`Modal`** | Tâche ponctuelle, formulaire court, détail d'un blocage | Largeurs `sm: 420px`, `md: 640px`, `lg: 880px` + `maxWidth: 92vw`, en-tête `navy` |
| **`Drawer`** | Édition riche d'une entité (`Charge`, `Prêt`, `Objectif`, `Placement`, `SyncReview`) | Largeurs `sm: 420px`, `md: 560px`, `lg: 720px` + `maxWidth: 92vw` |
| **`ConfirmDialog`** | Confirmation destructive ou de réinitialisation | `Modal` `size="sm"`, boutons **B2** (`Annuler`) + **B9** (`dangerSolid`) |
| **`Popover`** | Panneau contextuel ancré (ex. transactions rattachées dans `Pointage`) | Fond `panel`, `border: line`, `shadow.md`, `radius.lg` |

---

## 10. Navigation interne, chargement et listes vides

- **`TabBar`** : barre horizontale d'onglets soulignés (actif : texte `pine` + soulignement `2px solid pine` ; inactif : texte `inkSoft`).
- **`LoadingState`** : **toujours rendu à l'intérieur d'`AppLayout`** (le menu latéral reste visible sur les 10 pages, y compris `overview.html`), centré dans la zone de contenu (`minHeight: 260`), message `Chargement en cours…` en `inkSoft`.
- **`EmptyState`** : bloc centré (`minHeight: 120`), message contextualisé en `inkSoft`, action éventuelle en **B3** (`pineOutline`).

---

## 11. Dérogations assumées et documentées

1. **Rapports imprimables PDF** (`amortization-report.js`, `patrimoine-report.js`) : documents HTML autonomes, nuances dérivées de la palette §2, `window.alert` toléré uniquement pour l'erreur de pop-up bloquée.
2. **Lecteur vidéo plein écran** (`help-modal.js`) : thème sombre `#000` pour le visionnage vidéo.
3. **Barre latérale sombre** (`app-layout.js`) : surface `navy` fixe.
4. **Séries multi-courbes** (`charts.js`) : tableau `chartCategorical` (10 couleurs déclarées dans `tokens.js`).

---

## 12. Périmètre de reprise après validation de ce document

Une fois ce document validé (et éventuellement ajusté selon vos préférences), la reprise s'appliquera **systématiquement** aux éléments suivants, sans style inline divergent :

1. **Socle commun** : `ui-base.js` (`EditableTable` bouton `+ Ajouter une ligne` → **B5**, `Field` / `fileButtonStyle` → **B4**, `Button` taille `xs` `3px 8px`), `help-modal.js` (`HelpBadge` → **B14** `20px`), `charts.js` (12 boutons → **B11** `xs`).
2. **`import.html` / `import-view.js`** : harmoniser le bouton fichier (**B4**), `Synchroniser` (**B3**), `Ventiler` (**B7**), `Réappliquer les règles` (**B2**), filtres (**B11**), `+ Ajouter une ligne` (**B5**).
3. **`pending.html` / `pending-view.js`** : aligner les 4 derniers `<button>` bruts, les inputs/selects (§6) et les cartes KPI (§8).
4. **`pointage.html` / `pointage-view.js`** : migrer les 15 `<button>` bruts vers **B1–B13**.
5. **`analyse.html` / `analyse-view.js`** + `objectif-card.js` + `loans-panel.js` + `loan-advice-panel.js` + `rate-suggestion.js` : migrer les boutons bruts et supprimer les surcharges `style={{ background: ... }}` sur `Button`.
6. **`settings.html` / `settings-view.js`** : migrer les 11 `<button>` bruts et aligner les inputs/selects.
7. **`cashflow.html`, `patrimoine.html`, `impots.html`, `retraite.html`, `overview.html`** : migrer les derniers boutons bruts (`cashflow`: 1, `patrimoine`: 2, `retraite`: 2) et aligner champs/cartes.
8. **`help-modal.js`** : migrer les boutons hors lecteur vidéo plein écran vers **B2/B3/B11/B12/B13**.
