# 31 — Charte graphique UI : rationaliser popups, tiroirs, alertes, tableaux et tuiles

Statut : 🟡 à valider

Périmètre : exclusivement le front-end `view/` (vanilla JS + React, sans build). Aucun changement
back-end. Ce document ne modifie aucun écran : il fixe les règles qui serviront ensuite à les
reprendre un par un (chantier séparé, voir §15).

Méthode : chaque constat ci-dessous s'appuie sur une occurrence réelle du dépôt, référencée
`fichier.js:ligne`, relevée par lecture du code au moment de la rédaction (pas une supposition).
L'objectif est qu'aucun écran existant — y compris les cas limites (rapports imprimables, panneau
contextuel, bandeau système) — ne soit oublié par les règles retenues.

## 1. Pourquoi ce document — état des lieux chiffré

| Élément | Valeurs distinctes relevées | Occurrences | Exemples (`fichier:ligne`) |
|---|---|---|---|
| `z-index` des éléments superposés | 20, 999, 1000, 1100, 1200, 1500, 9999, 999999 | 20+ | `pointage-view.js:1236` (20, panneau flottant), `help-modal.js:304` (999999, vidéo plein écran), `help-modal.js:688` (9999), `sync-status-panel.js:258` (9999), `pending-view.js:1415` (1500, toast), `pending-view.js:2444` (1100), `pending-view.js:3010` (1200) |
| Largeur de tiroir (drawer) | 400, 560 (×3), 580 (CSS), 720 px | 6 fichiers | `charges-panel.js:184`, `loans-panel.js:299`, `objectif-card.js:204` (560 identiques — bon signe), `sync-status-panel.js:268` (720), `components.css:185` (580) |
| Largeur de modale | 180 à 880 px, + `90vw`/`95vw`/`100%` | 25+ occurrences | `pending-view.js` seul contient 9 valeurs différentes (220 à 880) |
| Flou de fond (`backdrop-filter`) | `blur(2px)` ×6, `blur(3px)` ×12 | 18 | `patrimoine-view.js` (2px) vs `help-modal.js`, `import-view.js`, `pointage-view.js` (3px) |
| Voile de fond (couleur/opacité) | `rgba(0,0,0,.4)`, `.45`, `.5`, `rgba(35,42,46,.65)` | 18 | `charges-panel.js:182` (.4), `components.css:156` (.45), `help-modal.js:684` (.5 probable), `sync-status-panel.js:253` (teinte encre, pas noir pur) |
| Rayon de bordure en style inline (`borderRadius`) | 4, 5, 6, 7, 8, 10, 12, 14, 20, 999 px | 281 occurrences | toutes vues confondues |
| Fallback du token CSS `--radius-md` | 7px, 8px (= la vraie valeur du token), 10px, **dans le même fichier** | 3 | `components.css:41` (10px), `:72` (7px), `:89` (8px) — alors que `variables.css:28` définit `--radius-md: 8px` |
| Confirmation destructive | `window.confirm()` natif (navigateur) | 7 appels | `objectif-card.js:308`, `loans-panel.js:457`, `import-view.js:388`, `impots-view.js:80`, `pending-view.js:758`, `patrimoine-view.js:219`, `patrimoine-view.js:1131` |
| Message d'erreur bloquant | `window.alert()` natif (navigateur) | 8 appels | `amortization-report.js:227/233/300`, `patrimoine-report.js:235`, `pending-view.js:640/644`, `patrimoine-view.js:1122/1138`, `data-store.js:202` |
| Message transitoire de succès/info | Toast applicatif (bas-droite, une seule occurrence) vs `window.alert()` (centré, bloquant) pour le même type d'information | 2 mécanismes concurrents | Toast : `pending-view.js:1409` ; `window.alert` utilisé à la place d'un toast pour confirmer une action réussie : `patrimoine-view.js:1149` |
| Message persistant au niveau application | Bandeau en haut de page (non superposé) | 2 implémentations indépendantes | `update-banner.js`, `sync-status-panel.js` (bandeau résumé + tiroir de détail) |
| Liste d'entités éditables, même nature d'usage | Tuiles (`loans-panel.js`, `objectif-card.js`) **vs** tableau `EditableTable` (`charges-panel.js`, `patrimoine-view.js`, `cashflow-view.js`, `impots-view.js`, `retraite-view.js`, `settings-view.js`, `import-view.js`) | 2 familles pour un même besoin | Un prêt et une ligne de charge récurrente sont tous deux « une entité financière avec montant, dates, taux, actions » — l'un est une tuile, l'autre une ligne de tableau |
| Lecture seule vs édition d'un tableau | `<table>` HTML natif en lecture seule, sans rapport visuel avec `EditableTable` | 7 fichiers avec `<table>` brut | `overview-view.js`, `cashflow-view.js`, `analyse-view.js`, `pointage-view.js` |
| Palette d'un rapport imprimable | Palette parallèle, non dérivée des tokens, propre aux deux rapports | 12 couleurs supplémentaires, non réutilisées ailleurs | `amortization-report.js:170-198` : `#C9A227`, `#FFF9E6`, `#F1F6F3`, `#ECE6D8`, `#8A9096`, `#E4F0EA`, `#C9BFA6`, `#E7EEF8`, `#1F4E79`, `#FFF2D6`, `#7A5B00`, `#4A5257` |
| Largeur réactive (mobile) des overlays | 3 fichiers seulement combinent une largeur cible **et** un plafond `vw` | 3 sur 9+ | `charges-panel.js`, `loans-panel.js`, `objectif-card.js` (`maxWidth: '92vw'`) ont le réflexe ; `sync-status-panel.js:268`, `import-view.js:414/1392`, `pointage-view.js:1575`, `pending-view.js` (9 modales) ne l'ont pas |
| Bouton d'action primaire | 49 déclarations inline indépendantes, chacune avec son propre padding/rayon/taille | 49 occurrences, 12 fichiers | `analyse-view.js`, `cashflow-view.js`, `import-view.js`, `impots-view.js`, `overview-view.js`, `patrimoine-view.js`, `pending-view.js`, `pointage-view.js`, `retraite-view.js`, `settings-view.js`, `help-modal.js`, `sync-status-panel.js` ; un seul fichier a factorisé un composant `Button` local, non partagé : `loan-advice-panel.js:252` |
| Espacement (`padding` inline) | Dizaines de paires voisines mais jamais égales | ex. `"8px 10px"` ×40, `"9px 10px"` ×15, `"8px 14px"` ×13, `"9px 14px"` ×14 | toutes vues confondues — même symptôme que les rayons, jamais traité |
| Explication d'un champ/élément à l'utilisateur | 3 mécanismes concurrents : `title` HTML natif (infobulle navigateur, non stylée), `FieldHint` (infobulle stylée maison), mini-rendu markdown privé à l'aide en ligne | `title` : 120+ occurrences dans 10/10 vues ; `FieldHint` : 1 vue sur 10 | `FieldHint` : `ui-base.js:186`, utilisé uniquement par `patrimoine-view.js` ; `title` : toutes les vues (ex. `analyse-view.js` : 26 occurrences) ; mini-rendu markdown (gras/italique/code) : `help-modal.js:875` |
| Onglets internes à un écran | Classe CSS dédiée jamais consommée, fonction de style dupliquée à l'identique | `.nav-tab-btn` (`components.css:196`) : 0 usage JS ; `TAB_STYLE` : 2 copies identiques | `analyse-view.js:1151` et `settings-view.js:684` définissent chacune leur propre `TAB_STYLE`, strictement identique à l'autre et aux règles mortes de `.nav-tab-btn` ; `help-modal.js` a un 2ᵉ patron de navigation, structurellement différent (liste latérale de sections, pas une barre horizontale) |
| Bascule on/off (réglage booléen) | Composant `Switch` stylisé (pilule) **vs** case à cocher native, pour le même type de réglage | `Switch` : 1 implémentation, 1 fichier ; case à cocher native : 8+ réglages dans l'écran le plus concerné par les bascules | `charges-panel.js:87` (`Switch`) vs `settings-view.js` (8+ `type: "checkbox"`, dont `sweepEnabled` à la ligne 1034) |
| Barre de progression / jauge | 3 implémentations indépendantes, hauteur/rayon/couleur de piste/durée de transition tous différents | 3 fichiers, 0 composant partagé | `objectif-card.js:128` (hauteur 10px, rayon 999 = pilule, piste `panelAlt`) ; `analyse-view.js:1575` (hauteur 8px, rayon 4px, piste `panelAlt`, transition 0.4s) ; `overview-view.js:88` (hauteur 12px, rayon 6px, piste **`line`** — plus foncée que les deux autres —, transition 0.5s) |
| Iconographie | Aucun système d'icônes ; glyphes Unicode et emoji choisis au cas par cas, sans inventaire ni sens figé | `view/icons/` ne contient que la favicon de l'app | glyphes UI : `✕` (supprimer), `▾` (replier), `ⓘ` (aide) ; emoji de l'aide en ligne : 🚀 💡 🎯 ⏳, sans lien avec les glyphes ci-dessus ni entre eux |
| État de chargement initial d'une vue | 3 rendus différents ; 3 vues sans aucun rendu (écran vide possible le temps du chargement) | 3 patrons + 3 vues muettes | `settings-view.js:671` (texte centré, `padding: 20`), `retraite-view.js:430` (bloc flex centré, `minHeight: 200px`), `impots-view.js:87` (bloc flex centré, `minHeight: 60vh`) ; aucun rendu conditionné à `loading` : `pointage-view.js`, `analyse-view.js`, `pending-view.js` |
| Palette des graphiques (`charts.js`) | Réutilise correctement les 6 couleurs de marque, mais ajoute 6 couleurs supplémentaires non déclarées pour les séries multiples | 6 couleurs hors charte | `#D9534F`, `#D35400`, `#8E44AD`, `#6B3FA0`, `#17A2B8`, `#4A7C59` — légitime (5 tons sémantiques ne distinguent pas 10 catégories), mais ni nommées ni figées |
| Police de caractères (`fontFamily`) | `variables.css` déclare déjà `--font-serif`/`--font-mono`/`--font-sans`, mais `tokens.js` (objet `C`, consommé par le JS) n'expose aucun équivalent | 6+ fichiers recopient la chaîne en dur | `'Newsreader', serif` recopié tel quel dans `ui-base.js:309`, `objectif-card.js:126/207`, `loans-panel.js:148/302`, `tresorerie-header.js:64/76`, `help-modal.js:728/826/858` ; `'IBM Plex Mono', monospace` recopié dans `ui-base.js:78/121/385/456`, `loans-panel.js:129/230`, `charges-panel.js:159` |
| Taille de police (`fontSize` inline) | 17 valeurs distinctes en usage, aucune échelle déclarée | 700+ occurrences | `11` (144×), `11.5` (100×), `12` (179×), `12.5` (127×), `13` (77×), `14` (30×), `10.5` (28×), `16`/`20` (22× chacun), `18`/`10` (18× chacun), `13.5` (10×), `15`/`22` (7× chacun), `17` (6×), `24` (5×), `9` (1×) — même symptôme que les rayons en style inline, jamais traité pour le texte |
| État interactif d'un contrôle (survol / désactivé) | Chaque composant réimplémente son propre `onMouseEnter`/`onMouseLeave` ; l'opacité « désactivé » diverge déjà d'un fichier à l'autre ; le changement de fond au survol est instantané, aucune transition CSS | 8 fichiers pour le survol, 2 valeurs différentes pour l'opacité désactivée | Survol ad hoc : `ui-base.js:257-258` (`IconBtn`, changement de `background` sans transition), `loans-panel.js`, `objectif-card.js`, `tresorerie-header.js`, `analyse-view.js`, `patrimoine-view.js`, `pointage-view.js`, `help-modal.js` ; opacité désactivée : `loans-panel.js:200` (`0.5`) vs `loan-advice-panel.js:269-270` (`0.6`) pour le même type de bouton |
| Poids de police (`fontWeight`) | Globalement sain (600/700 dominants, 400 pour le texte courant), mais 2 valeurs isolées sans rôle identifié | 403 occurrences dont 2 isolées (1 chacune) | `import-view.js:444` (`500`), `pending-view.js:1671` (`800`) — toutes deux sans équivalent ailleurs dans le code |
| Interlignage (`lineHeight`) | 8 valeurs distinctes en usage, aucune échelle déclarée | 30 occurrences | `1` (3×), `1.3` (1×, `help-modal.js:194`), `1.35` (1×), `1.4` (9×, `overview-view.js:145/186`), `1.45` (3×), `1.5` (8×, `settings-view.js:355/406`), `1.55` (2×), `1.6` (3×, `settings-view.js:374/494`) |

Constat transverse : la quasi-totalité de l'interface est rendue en React avec des styles inline
(`style={{...}}`), pas en CSS. Les tokens de couleur existent déjà et sont globalement bien
respectés côté JS (`tokens.js`, objet `C`, repris en fallback partout : `C.pine || "#2F5D50"`), et
leur usage *sémantique* (pine=positif, brick=négatif, gold=attention) est déjà sain partout où il a
été vérifié — y compris dans des composants non audités lors de la première version de ce document
(`sync-status-panel.js:44-45`, `update-banner.js:48-49`, le bloc de verdict de
`loan-advice-panel.js:416`). En revanche, **aucun token équivalent n'existe pour les rayons, ombres,
z-index, largeurs figées, flous, espacements, durées d'animation, polices et tailles de texte**, et
**aucun composant partagé n'existe pour le bouton, la bascule on/off, la jauge, l'état de
chargement/vide, l'onglet interne ou l'info-bulle**, ni de règle commune pour leurs états de survol
ou de désactivation : chaque écran les invente localement, au pixel près, ce qui explique la
dispersion ci-dessus bien plus qu'un manque de rigueur ponctuel. À l'inverse, le focus clavier est
déjà traité une bonne fois pour toutes au niveau global (`base.css:36-44` : `input:focus`/
`select:focus`/`textarea:focus` avec anneau `box-shadow` + bordure `pine`, `button:focus-visible`
avec contour `pine`) — c'est le seul état d'interaction qui n'a *pas* besoin d'être repris dans les
composants partagés du §4, qui doivent au contraire veiller à ne pas le recouvrir.

## 2. Principes directeurs

1. **Source unique de vérité par valeur.** Une couleur, un rayon, une ombre, un z-index, une durée
   d'animation ne doivent exister qu'à un seul endroit déclaratif. Le code applicatif les
   *référence*, il ne les *invente* jamais en dur.
2. **Un seul composant par fonction, partagé.** Il existe désormais un unique composant pour
   « confirmer une suppression », un unique composant pour « afficher un message transitoire », etc.
   — jamais une réimplémentation par écran.
3. **Le choix du composant dépend de la nature de l'interaction, pas des habitudes du moment.**
   Les §5 à §9 fixent des grilles de décision explicites, applicables à tout nouvel écran sans
   déduction.
4. **Zéro API navigateur native dans le code applicatif.** `window.alert`, `window.confirm`,
   `window.prompt` sont interdits en dehors des deux rapports imprimables (§9, cas particulier).
5. **Le mobile n'est pas un cas particulier traité après coup.** Toute surface superposée
   (modale, tiroir, panneau contextuel) doit définir sa largeur cible **et** son plafond relatif au
   viewport dans la même déclaration.
6. **Toute dérogation est documentée**, pas silencieuse : un écran qui s'écarte sciemment de la
   charte (ex. rapport imprimable) doit dire pourquoi dans ce document, pas être un oubli.

## 3. Tokens — ce qui existe, ce qui manque

### 3.1 Déjà correct : la couleur

`view/css/variables.css` et `view/js/tokens.js` (objet `C`) portent déjà la même palette. Elle est
conservée telle quelle, avec une sémantique à présent **actée et obligatoire** (elle existe déjà en
pratique mais n'était nulle part écrite noir sur blanc) :

| Rôle sémantique | Token | Usage autorisé |
|---|---|---|
| Positif / validé / succès | `pine` / `pineSoft` | solde positif, badge de statut validé, bouton d'action constructive (« + Ajouter »), toast de succès |
| Négatif / danger / suppression | `brick` / `brickSoft` | solde négatif, bouton/action destructive, badge d'alerte bloquante, toast d'erreur |
| Attention / estimation / non bloquant | `gold` / `goldSoft` | badge « ⏳ Estimé », avertissement non bloquant, toast d'avertissement |
| Information neutre / système | `navy` / `navySoft` (+ `navyDark`, `navyLight`, `navyTextMuted`, `navyTextSubtle`) | bandeau système, badge informatif, toast neutre, encart `Callout` informatif |
| Texte et fond | `ink`, `inkSoft`, `paper`, `panel`, `panelAlt`, `line` | texte principal/secondaire, fonds de carte, séparateurs |

Règle de non-régression : `C` (`tokens.js`) et `:root` (`variables.css`) doivent rester des miroirs
exacts l'un de l'autre. Aujourd'hui `variables.css` expose déjà `navyDark/navyLight/navyTextMuted/
navyTextSubtle` que `C` n'expose pas encore (`tokens.js:7-21`) — à aligner dans le même mouvement
que l'extension du §3.2, pour que le composant Modal/Drawer unique puisse les utiliser.

Interdiction immédiate : plus aucun fallback CSS littéral divergent du token (cas de
`components.css:41/72/89` relevé en §1). Un fallback, s'il est conservé pour la robustesse, doit
toujours recopier exactement la valeur déclarée dans `variables.css`.

### 3.2 À créer : rayon, ombre, z-index, largeur, flou, durée

Ces valeurs n'ont aujourd'hui aucun équivalent dans `tokens.js`, alors que l'essentiel de l'UI est
du style inline React — c'est la cause racine de la dispersion du §1. À ajouter dans `tokens.js`
(miroir dans `variables.css` pour les quelques composants purement CSS) :

```js
const radius = { sm: 4, md: 8, lg: 12, xl: 16, pill: 999 };
const shadow = {
  sm: "0 1px 3px rgba(0, 0, 0, 0.06)",
  md: "0 4px 12px rgba(0, 0, 0, 0.08)",
  lg: "0 8px 24px rgba(0, 0, 0, 0.12)",
  drawer: "-4px 0 24px rgba(0, 0, 0, 0.15)"
};
const z = {
  popover: 40,      // panneau contextuel flottant, non bloquant (§7.4)
  overlayScrim: 1000,  // voile + contenu d'une modale ou d'un tiroir (§7.2/7.3)
  confirmDialog: 1100, // confirmation destructive, toujours au-dessus d'une modale/tiroir ouvert
  toast: 1200,         // message transitoire, toujours visible au-dessus de tout le reste
  banner: 1300,        // réservé aux cas exceptionnels de bandeau superposé (§8.3)
  fullscreenMedia: 1400 // vidéo tutoriel plein écran (cas unique, help-modal.js)
};
const overlay = {
  scrim: "rgba(35, 42, 46, 0.55)", // teinte encre (color-ink), pas de noir pur ni de teinte propre
  blur: "blur(3px)"                 // valeur unique retenue (déjà majoritaire : 12 occurrences sur 18)
};
const drawerWidth = { sm: 420, md: 560, lg: 720 }; // + maxWidth: "92vw" systématique
const modalWidth  = { sm: 420, md: 640, lg: 880 }; // + maxWidth: "92vw" systématique
const duration = { fast: "0.15s", base: "0.2s", slow: "0.25s" };
const space = { xs: 4, sm: 8, md: 12, lg: 16, xl: 20, xxl: 24 }; // padding/gap — remplace les
                                                                   // paires voisines jamais égales
                                                                   // relevées en §1 ("8px 10px" vs
                                                                   // "9px 10px" vs "8px 14px"...)
const controlState = {
  hoverOverlay: "rgba(0, 0, 0, 0.05)",  // assombrissement constant au survol, quelle que soit la variante
  activeOverlay: "rgba(0, 0, 0, 0.1)",  // idem au clic maintenu
  disabledOpacity: 0.5,                 // valeur déjà la plus répandue (loans-panel.js:200) — remplace
                                         // le 0.5 vs 0.6 relevé en §1 ; ne s'applique jamais au focus
                                         // clavier, déjà géré globalement (voir §1, constat transverse)
  transition: `background-color ${duration.fast} ease` // aujourd'hui le changement de fond au survol
                                                          // est instantané (ui-base.js:257-258, §1) ;
                                                          // reprend duration.fast plutôt qu'une durée
                                                          // propre à l'état de survol
};
const toast = { visibleMs: 6000 }; // reprend tel quel le délai déjà en place dans pending-view.js:381
```

Ces constantes seront exportées par `tokens.js` au même titre que `C`, pour que chaque composant
partagé (§4) les consomme au lieu de recopier un chiffre. La valeur numérique ci-dessus pour chaque
token a été choisie en reprenant, à chaque fois que c'était possible, **la valeur déjà la plus
fréquente dans le code existant** plutôt qu'une valeur arbitraire (ex. `blur(3px)`, largeur de
tiroir 560px, voile `.55` proche de la moyenne des `.4/.45/.5/.65` relevés) — pour limiter l'écart
visuel perçu par l'utilisateur au moment de la reprise des écrans. `space` ne couvre que le
`padding`/`gap` des composants ; les marges entre grands blocs de page (`SectionCard`, `KPI`)
restent celles déjà en place (`marginBottom: 20/22`), non remises en cause.

### 3.3 Palette catégorielle (graphiques multi-séries)

Les 6 couleurs de marque (§3.1) distinguent un *statut* (positif/négatif/attention/neutre), pas des
*catégories arbitraires* (ex. 8 postes de dépense sur un même graphique) — `charts.js` a donc
raison d'en ajouter. La dispersion relevée en §1 ne porte pas sur ce principe, mais sur l'absence de
liste figée : à déclarer une fois pour toutes dans `tokens.js`, en reprenant telles quelles les 6
couleurs déjà utilisées (aucune n'est à inventer) :

```js
const chartCategorical = [
  "#2F5D50", // pine (déjà utilisé comme 1er ton de marque)
  "#A8503C", // brick
  "#93802E", // gold
  "#28394A", // navy
  "#D9534F", "#D35400", "#8E44AD", "#6B3FA0", "#17A2B8", "#4A7C59" // tons déjà en usage dans charts.js
];
```

Règle d'usage : un graphique à catégories pioche dans `chartCategorical`, dans l'ordre, sans sauter
de ton ; un graphique à statut (positif/négatif/estimé) continue d'utiliser les tokens sémantiques
du §3.1, jamais cette palette.

### 3.4 Typographie

Même lacune que le §3.2, mais pour le texte : `variables.css` déclare déjà trois familles de police
(`--font-serif`, `--font-mono`, `--font-sans`, voir `variables.css:14-17`), correctement consommées
par le CSS pur (`base.css:7`, `components.css:21/58/82`, `layout.css:94`) — mais `tokens.js` (objet
`C`, consommé par le JS, qui porte l'essentiel de l'UI) n'en expose aucun équivalent, exactement le
même défaut de miroir déjà relevé pour `navyDark`/`navyLight` en §3.1. Conséquence : 6+ fichiers
recopient la chaîne `"'Newsreader', serif"` ou `"'IBM Plex Mono', monospace"` en dur (§1), et la
taille de police (`fontSize` inline) n'a jamais eu d'échelle, d'où 17 valeurs différentes en usage
(§1). À ajouter dans `tokens.js` (miroir dans `variables.css` déjà fait pour les familles, à créer
pour l'échelle de taille) :

```js
const fontFamily = {
  sans: "'Source Sans Pro', 'Helvetica Neue', Arial, sans-serif", // texte courant (= --font-sans)
  serif: "'Newsreader', Georgia, serif", // titres de carte/tiroir, montants mis en avant (= --font-serif)
  mono: "'IBM Plex Mono', monospace"     // valeurs numériques tabulaires (= --font-mono)
};
const fontSize = {
  xs: 11,    // libellés secondaires, méta-information (valeur déjà la plus fréquente avec 12 : 144 occ.)
  sm: 12.5,  // texte courant des tableaux et listes (valeur déjà la plus fréquente : 127 occ.)
  base: 13,  // texte de corps standard
  md: 16,    // sous-titres de section, montant mis en avant dans une carte
  lg: 20,    // titre de tiroir/modale (`h3`)
  xl: 24     // chiffre clé isolé (KPI), usage rare et volontairement distinct
};
const fontWeight = { regular: 400, medium: 600, strong: 700 }; // reprend les 3 valeurs déjà dominantes
                                                                 // (600/700 sur 403 occurrences, 400
                                                                 // pour le texte courant) ; les 2
                                                                 // valeurs isolées (500, 800, §1) sont
                                                                 // à faire rentrer dans l'une des 3
                                                                 // lors de la reprise, pas à conserver
const lineHeight = { tight: 1.3, base: 1.45, loose: 1.6 }; // remplace les 8 valeurs dispersées relevées
                                                             // en §1 (1, 1.3, 1.35, 1.4, 1.45, 1.5,
                                                             // 1.55, 1.6) ; `tight` pour un titre sur
                                                             // une ligne, `base` pour un paragraphe
                                                             // court (le plus fréquent), `loose` pour
                                                             // un bloc de texte explicatif plus dense
```

Règle d'usage : `fontFamily.serif` reprend l'usage déjà cohérent constaté dans le code (titres de
tuile/tiroir, montants mis en avant) ; `fontFamily.mono` reste réservé aux valeurs numériques
alignées en colonne (montants, taux) ; `fontFamily.sans` est la valeur par défaut, héritée du
`<body>` (`base.css:7`), à ne préciser en JS que dans les rares cas où un ancêtre impose une autre
police. `fontSize`/`fontWeight`/`lineHeight` ne couvrent que le texte des composants partagés du §4 ;
un texte déjà correctement dimensionné par une règle CSS existante (ex. `components.css`) n'est pas
remis en cause par ces échelles. Comme pour les tokens du §3.2, chaque échelle retient autant que
possible une valeur déjà largement majoritaire dans le code existant plutôt qu'une valeur arbitraire,
pour limiter l'écart visuel perçu lors de la reprise des écrans.

## 4. Composants partagés à faire exister (un seul par fonction)

| Composant | Rôle | Remplace |
|---|---|---|
| `Modal` | Overlay centré, bloquant, action courte et autonome | les blocs `position:'fixed', ... justifyContent:'center'` dupliqués (`patrimoine-view.js`, `import-view.js`, `pointage-view.js`, `pending-view.js`…) |
| `Drawer` | Panneau latéral, bloquant, édition longue / détail d'entité | les 3 blocs quasi identiques de `charges-panel.js`, `loans-panel.js`, `objectif-card.js`, et les variantes de `sync-status-panel.js`, `import-view.js`, `pointage-view.js` |
| `ConfirmDialog` | Confirmation destructive, bloquante, un message + deux boutons | tous les `window.confirm(...)` (§1) |
| `ToastProvider` / `useToast()` | Message transitoire non bloquant (succès / info / avertissement / erreur) | tous les `window.alert(...)` utilisés pour un retour informatif (§1), et le toast local déjà présent dans `pending-view.js` (à en faire l'implémentation de référence, déplacée dans ce composant partagé) |
| `Popover` | Panneau contextuel flottant, non bloquant, ancré à un déclencheur, fermeture au clic extérieur | le panneau flottant déjà présent dans `pointage-view.js:1229` (bon pattern, à généraliser et nommer, pas à réinventer) |
| `Banner` | Bandeau persistant en haut de page, non superposé par défaut | fusion de `update-banner.js` et du bandeau résumé de `sync-status-panel.js` (voir §8.3) |
| `EditableTable` (existant, `ui-base.js`) | Tableau unique, lecture seule ou éditable selon les colonnes | tous les `<table>` HTML bruts hors rapports imprimables (§5) |
| `Button` | Bouton d'action, 4 variantes (§10) | les 49 déclarations inline d'un bouton primaire (§1) ; base reprise de `loan-advice-panel.js:252` |
| `Toggle` | Bascule on/off stylisée (§11) | le `Switch` de `charges-panel.js:87` (généralisé) et les cases à cocher natives utilisées pour un réglage booléen dans `settings-view.js` |
| `ProgressBar` | Jauge de progression (§11) | les 3 implémentations indépendantes de `objectif-card.js`, `analyse-view.js`, `overview-view.js` |
| `LoadingState` / `EmptyState` | Attente de données / liste vide (§12.3) | les 3 rendus différents de `settings-view.js`, `retraite-view.js`, `impots-view.js`, et l'absence de rendu dans `pointage-view.js`, `analyse-view.js`, `pending-view.js` |
| `TabBar` | Barre d'onglets horizontale interne à un écran (§12.4) | les copies identiques de `TAB_STYLE` (`analyse-view.js:1151`, `settings-view.js:684`) et la classe CSS `.nav-tab-btn` jamais consommée |

`SectionCard`, `KPI` et `Field`/`EditableTable` (`ui-base.js`) sont déjà corrects et uniques — rien
à changer, ils servent de patron de référence pour la manière de livrer un composant partagé
(tokens en fallback, une seule implémentation, consommé par toutes les vues).

## 5. Tableaux : lecture seule vs édition

**Règle unique : `EditableTable` sert dans les deux cas.** Une colonne porte `type: "readonly"` (ou
`readOnly: true`) quand l'utilisateur ne doit pas pouvoir la modifier ; elle garde alors le même
habillage visuel (police, alignement, densité) qu'une colonne éditable — seule la présence d'un
champ de saisie change. Un tableau 100 % en lecture seule est un `EditableTable` dont *toutes* les
colonnes sont `readonly` et sans `onAdd`/`onRemove` : il ne doit pas redevenir un `<table>` HTML
tapé à la main, dont l'habillage dérive silencieusement de celui des tableaux éditables (cas relevé
en §1 : `overview-view.js`, `cashflow-view.js`, `analyse-view.js`, `pointage-view.js` ont chacun
leur propre `<table>`).

Exception assumée et documentée : les deux rapports imprimables (`amortization-report.js`,
`patrimoine-report.js`) restent en HTML/CSS autonome, car ce sont des documents destinés à
l'impression dans une fenêtre dédiée (`window.open` + `document.write`), pas des écrans interactifs
— voir §9.

## 6. Liste d'entités : tuile ou tableau ?

Grille de décision, à appliquer sans exception à toute nouvelle liste de données :

| Critère | Tuile (card) | Tableau (`EditableTable`) |
|---|---|---|
| Nombre de champs par élément | ≤ 4-5, avec un champ dominant (ex. libellé + montant) mis en avant visuellement | > 5, tous de poids comparable |
| Densité attendue | L'utilisateur regarde 2 à 10 éléments à la fois, en profondeur | L'utilisateur scanne ou compare 10+ lignes rapidement |
| Actions disponibles par élément | Plusieurs actions riches (voir détail, simuler, supprimer, dupliquer…) justifiant un tiroir de détail par élément | Une ou deux actions simples (modifier une cellule, supprimer la ligne) |
| Hétérogénéité des éléments | Les éléments diffèrent fortement entre eux (ex. un prêt amortissable vs un prêt in fine) | Les éléments sont structurellement identiques (mêmes colonnes pour tous) |

Application rétroactive (à traiter dans le chantier de reprise, §15, pas ici) : les prêts
(`loans-panel.js`) et les objectifs (`objectif-card.js`) correspondent au profil « tuile » (peu de
champs dominants, actions riches, forte hétérogénéité : prêt amortissable/in fine/relais, objectif
d'épargne/de remboursement) — **ce choix est confirmé**, pas remis en cause. Les charges
récurrentes (`charges-panel.js`, déjà en tableau) et les lignes de trésorerie/patrimoine
correspondent au profil « tableau » — **également confirmé**. Le seul problème relevé n'est donc pas
le choix tuile/tableau lui-même (il est déjà cohérent avec cette grille a posteriori), mais
l'absence de cette grille écrite : un futur écran risquait de trancher au hasard. Elle devient la
référence pour toute nouvelle liste.

## 7. Overlays : modale, tiroir, panneau contextuel — quand utiliser quoi

| Critère | Modale (`Modal`) | Tiroir (`Drawer`) | Panneau contextuel (`Popover`) |
|---|---|---|---|
| Blocage de la page | Oui (voile + focus piégé) | Oui (voile + focus piégé) | Non — reste de la page utilisable |
| Longueur du contenu | Court, une seule intention (confirmer, saisir 1-3 champs, afficher un message) | Long, plusieurs sections (détail d'une entité, formulaire complet, historique) | Très court, contextuel à un élément précis de la page |
| Position | Centrée | Ancrée à un bord (droite) | Ancrée près du déclencheur (pas de position fixe) |
| Exemple déjà conforme | — | `charges-panel.js`, `loans-panel.js`, `objectif-card.js` (gabarit à généraliser) | `pointage-view.js:1229` (gabarit à généraliser) |
| Largeur | `modalWidth.sm/md/lg` (§3.2) selon le nombre de champs, jamais une valeur libre | `drawerWidth.sm/md/lg` (§3.2), jamais une valeur libre | Dimensionnée au contenu, pas de règle de largeur fixe |
| Mobile | `maxWidth: "92vw"` systématique en plus de la largeur cible | idem | Peut se transformer en plein écran sous le seuil `@media (max-width: 900px)` déjà utilisé pour la sidebar (`layout.css:253`), à réutiliser pour cohérence |

Règle de départage quand un écran hésite entre modale et tiroir : si le contenu tiendrait
confortablement sans défilement dans une boîte de 640×500px, c'est une modale ; sinon, ou si
l'utilisateur doit pouvoir garder un repère visuel sur la page derrière (ex. quelle ligne du
tableau il est en train de détailler), c'est un tiroir.

### 7.1 Confirmation destructive

Toute suppression ou action irréversible passe par `ConfirmDialog` (une variante figée de `Modal`,
largeur `modalWidth.sm`), jamais par `window.confirm()`. Le message reprend le même format déjà en
place (« Êtes-vous sûr de vouloir supprimer… ? », `objectif-card.js:308`) — seul le rendu change,
pas la formulation.

### 7.2–7.4 Empilement

Un `ConfirmDialog` peut s'ouvrir alors qu'un `Drawer` ou une `Modal` est déjà affiché (ex. supprimer
une ligne depuis un tiroir de détail) : c'est pourquoi `z.confirmDialog` (1100) est toujours
au-dessus de `z.overlayScrim` (1000). Un `Popover` ne doit en revanche jamais s'ouvrir par-dessus un
`Modal`/`Drawer` déjà ouvert (son déclencheur est alors masqué par le voile) : `z.popover` (40)
reste donc largement en dessous.

## 8. Feedback et alertes : quatre canaux, quatre usages distincts

| Canal | Composant | Position/scrim | Bloquant | Usage |
|---|---|---|---|---|
| Validation de champ | déjà géré localement par les composants de formulaire (`ui-base.js`) | sous le champ concerné | Non | « Montant invalide », erreur de saisie — aucun changement nécessaire ici |
| Message transitoire | `Toast` (`useToast()`) | fixe, bas-droite, `z.toast` (1200) | Non | confirmation de succès, erreur réseau non bloquante — **remplace tous les `window.alert()`** |
| Confirmation destructive | `ConfirmDialog` | centré, `z.confirmDialog` (1100) | Oui | **remplace tous les `window.confirm()`** |
| Bandeau système | `Banner` | haut de page, dans le flux (pas en superposition par défaut) | Non | mise à jour disponible, incident de synchronisation — fusion de `update-banner.js` et du résumé de `sync-status-panel.js` |

### 8.1 Pourquoi le toast est unique à bas-droite

`pending-view.js:1397-1452` contient déjà une implémentation de toast correcte et complète (message + action optionnelle + fermeture), simplement locale à cette vue. Elle devient l'implémentation de
référence du composant partagé, déplacée telle quelle (sans redesign) vers un module commun
consommé par toutes les vues qui utilisaient `window.alert()` à la place (§1). Deux comportements
déjà présents dans cette implémentation de référence sont conservés à l'identique par
`ToastProvider`, car ils sont implicites dans le code actuel et doivent être explicités pour ne pas
se perdre lors du déplacement : fermeture automatique après `toast.visibleMs` (6000 ms, §3.2,
`pending-view.js:381`) et un seul toast visible à la fois — un nouvel appel à `useToast()` remplace
le toast en cours plutôt que de l'empiler (pas de file d'attente à introduire).

### 8.2 Pourquoi pas de bandeau en haut *et* de toast en bas pour la même information

Une information qui concerne l'état général de l'application dans la durée (mise à jour
disponible, file de synchronisation en échec) est un `Banner` : elle reste visible tant que la
situation n'est pas résolue, sans que l'utilisateur ait à rouvrir quoi que ce soit. Une information
qui concerne le résultat d'une action ponctuelle de l'utilisateur (j'ai cliqué sur « enregistrer »)
est un `Toast` : elle disparaît d'elle-même, l'utilisateur n'a rien à faire. Les deux canaux ne se
substituent jamais l'un à l'autre.

### 8.3 Cas limite : le bandeau peut-il être superposé ?

`update-banner.js` est aujourd'hui dans le flux normal de la page (pas de `position: fixed`), donc
il pousse le contenu vers le bas — c'est le comportement par défaut retenu. Si un futur bandeau
devait rester visible y compris pendant un défilement (ex. alerte critique de synchronisation
pendant la consultation d'un long tableau), il peut passer en `position: sticky` ou `fixed`, avec
`z.banner` (1300) — volontairement **au-dessus** de `z.toast` dans l'échelle du §3.2 uniquement pour
ce cas d'exception documenté ; le comportement par défaut d'un `Banner` reste non superposé.

## 9. Rapports imprimables — exception documentée, pas un oubli

`amortization-report.js` et `patrimoine-report.js` ouvrent une fenêtre de navigateur autonome
(`window.open` + `document.write`) pour produire un document destiné à l'impression. Cette fenêtre
n'a pas accès aux CSS/JS de l'application (document HTML généré de toutes pièces) : elle ne peut
donc pas consommer `EditableTable`, `Modal`, ni les tokens JS. Ce n'est pas un manquement à la
charte, c'est un cas d'usage différent (document imprimé, pas écran interactif), qui a ses propres
règles :

- la palette du rapport reste dérivée des tokens de couleur du §3.1 (teintes/nuances de
  `pine`/`gold`/`ink`/`line`), pas une palette inventée indépendamment — à corriger : les 12 couleurs
  relevées en §1 (`#C9A227`, `#8A9096`, `#1F4E79`…) seront remplacées par des nuances dérivées des
  6 couleurs existantes (ex. `#C9A227` → une nuance de `gold` #93802E, `#1F4E79` → une nuance de
  `navy` #28394A) lors de la reprise de ces deux fichiers ;
- `window.alert()` y reste acceptable **uniquement** pour signaler un blocage du navigateur
  (pop-up bloquée) au moment précis où aucune autre UI n'est disponible (la fenêtre de rapport n'a
  pas pu s'ouvrir) — c'est un message système du navigateur à propos du navigateur, pas un retour
  métier de l'application.

## 10. Boutons, badges et encarts

### 10.1 Boutons (`Button`)

**Règle unique : un seul composant `Button` couvrant l'ensemble des variantes, tailles et formes utilisées dans l'application.** Aucun `<button>` applicatif ne redéfinit localement ses couleurs, rayons ou paddings (hors `IconBtn` et `TabBar`).

| Variante | Usage | Fond | Texte | Bordure |
|---|---|---|---|---|
| `primary` | Action attendue de l'écran (« Enregistrer », « + Ajouter », « Valider ») | `pine` | blanc | `pine` |
| `secondary` | Action alternative standard (« Annuler », « Exporter », « Fermer ») | `panel` (blanc) | `ink` | `line` |
| `ghost` | Action discrète ou neutre (« Réinitialiser filtre », « Masquer ») | transparent | `inkSoft` | `line` |
| `pineOutline` | Action constructive secondaire / filtre actif / action positive en tableau | `pineSoft` | `pine` | `pine` |
| `navy` | Action système / navigation forte | `navy` | blanc | `navy` |
| `info` | Action informative / détail / consultation | `navySoft` | `navy` | `navy` |
| `warning` | Action d'avertissement / vérification / remise en attente | `goldSoft` | `gold` | `gold` |
| `danger` | Action destructive douce (ligne de tableau, suppression contextuelle) | `brickSoft` | `brick` | `brick` |
| `dangerSolid` | Confirmation destructive forte (`ConfirmDialog`, écrasement) | `brick` | blanc | `brick` |
| `dashed` | Bouton d'ajout en bas de liste (« + Ajouter une ventilation… ») | transparent | `pine` | `1px dashed pine` |
| `link` | Action secondaire inline à très faible emphase | transparent | `pine` | transparente |

Tailles (`size`) et forme (`pill`, `active`) :
- `size="xs"` : `padding: 2px 8px`, `fontSize.xs` (11px), `radius.sm` (4px) — actions compactes dans les cellules de tableau (`Import`, `Pending`, `Pointage`).
- `size="sm"` : `padding: 5px 10px`, `fontSize.sm` (12.5px), `radius.md` (8px) — barres d'outils, actions secondaires.
- `size="md"` (défaut) : `padding: 8px 14px`, `fontSize.sm` (12.5px), `radius.md` (8px) — boutons principaux de page et de modale.
- `pill={true}` : force `borderRadius: radius.pill` (999px) pour les boutons-filtres ou bascules de période.
- `active={true}` : bascule automatiquement un bouton `secondary` en `pineOutline` (état sélectionné homogène).

`IconBtn` (`ui-base.js`, déjà correct et unique) reste le composant dédié aux boutons *icône seule* (`✕`, `✏️`).

### 10.2 Badges et pilules (`Badge`)

Un seul composant `Badge` fige les pastilles de statut et étiquettes (plus de styles inline divergents entre tableaux) :

| Variante | Fond | Texte | Bordure | Usage |
|---|---|---|---|---|
| `neutral` | `panelAlt` | `inkSoft` | `line` | Statut neutre, catégorie par défaut, compteur |
| `success` | `pineSoft` | `pine` | `pine` (subtile ou pleine) | Validé, pointé, ventilé, règle active |
| `warning` | `goldSoft` | `gold` | `gold` | En attente, estimé, écart non bloquant |
| `danger` | `brickSoft` | `brick` | `brick` | Erreur, retard, chèque dépassé |
| `info` | `navySoft` | `navy` | `navy` | Information contextuelle, mode spécial |
| `solidSuccess` | `pine` | blanc | `pine` | Indicateur fort validé |
| `solidDanger` | `brick` | blanc | `brick` | Indicateur fort critique |

Tailles : `size="xs"` (compact dans les tableaux) et `size="sm"` (cartes/en-têtes), `pill={true}` par défaut (`radius.pill` ou `radius.sm` si `pill={false}`).

### 10.3 Encarts contextuels (`Callout`)

Tout bloc d'alerte, d'avertissement ou d'information intégré dans une vue ou une modale utilise `Callout` (`variant`: `"info"` | `"success"` | `"warning"` | `"danger"`), qui applique strictement la palette `navySoft`/`navy`, `pineSoft`/`pine`, `goldSoft`/`gold` ou `brickSoft`/`brick`. **Aucune couleur hexadécimale hors `tokens.js` (`#D97706`, `#FFFBEB`, `#16A34A`, `#2563EB`, `#DC2626`, etc.) n'est autorisée.**

États interactifs : `Button`, `IconBtn` et `Toggle` (§11.1) partagent la même mécanique d'état,
tirée de `controlState` (§3.2) plutôt que réinventée par composant — c'est déjà l'esprit de
l'implémentation actuelle d'`IconBtn` (`ui-base.js:257-258`, via `onMouseEnter`/`onMouseLeave`),
généralisée aux trois composants au lieu d'être ad hoc à un seul :

| État | Règle |
|---|---|
| Survol (hover) | Le fond s'assombrit de `controlState.hoverOverlay`, superposé à la couleur de fond de la variante (ex. `pine` + voile sombre pour `primary`, `transparent` + voile sombre pour `link`), avec la transition `controlState.transition` (0.15s) — remplace le changement instantané actuel (`ui-base.js:257-258`) |
| Appui (active) | Idem avec `controlState.activeOverlay`, plus prononcé, même transition |
| Désactivé (disabled) | `opacity: controlState.disabledOpacity` (0.5) et `cursor: 'default'`, jamais une autre valeur d'opacité par bouton (cas relevé en §1 : 0.5 vs 0.6) |
| Focus clavier | Non réimplémenté : hérité de la règle globale `button:focus-visible` (`base.css:42-44`) déjà appliquée à tout élément `<button>`, y compris `Button`/`IconBtn`/`Toggle` dès lors qu'ils rendent un `<button>` natif |

## 11. Bascules on/off et barres de progression

### 11.1 Bascule on/off (`Toggle`)

Un réglage booléen (« activer la synchronisation automatique », « notifications activées ») utilise
toujours le composant `Toggle` (généralisation du `Switch` déjà existant dans `charges-panel.js:87`
— **pas** une case à cocher native, aussi correcte soit-elle fonctionnellement. Les 8+ cases à
cocher de `settings-view.js` (ex. `sweepEnabled`, ligne 1034) sont exactement le cas d'usage visé
par `Toggle` : c'est l'écran qui concentre le plus de réglages booléens de toute l'application, donc
celui où l'incohérence actuelle (case native partout, sauf dans `charges-panel.js`) se voit le plus.
Une case à cocher native reste légitime uniquement quand la sémantique est « sélectionner », pas
« activer » (ex. sélection multiple de lignes dans un tableau pour une action groupée) — distinction
à trancher au cas par cas lors de la reprise d'écran, pas ici. `Toggle` suit les mêmes états
interactifs que `Button` (survol/appui/désactivé via `controlState`, focus hérité de la règle
globale — §10) ; seul l'état « activé/désactivé » lui-même (le booléen piloté) lui est propre et
reste porté par la couleur `pine`/`line` déjà en place dans `charges-panel.js:87`.

### 11.2 Barre de progression (`ProgressBar`)

Un seul composant `ProgressBar`, paramétré par une liste de segments `{ pct, color }` (pour
couvrir aussi bien une jauge mono-segment, ex. `overview-view.js`, qu'une jauge bicolore comme celle
de `objectif-card.js:128`, liquide + illiquide). Valeurs figées une fois pour toutes (au lieu des 3
jeux de hauteur/rayon/piste/transition relevés en §1) :

```js
const progressBar = {
  height: 10,                               // valeur médiane des 3 relevées (8/10/12)
  radius: radius.pill,                      // cohérent avec les badges (déjà en pilule, §3.1)
  track: C.panelAlt,                        // écarte `line`, plus sombre et moins lisible en fond de jauge
  transition: `width ${duration.slow} ease` // 0.25s, cohérent avec duration (§3.2)
};
```

## 12. Aide en ligne, info-bulles et navigation interne (onglets)

### 12.1 Info-bulle vs texte d'aide

Deux mécanismes suffisent, chacun avec un rôle strict — le `title` HTML natif n'est **pas** éliminé,
il est cantonné à son seul usage légitime :

| Besoin | Mécanisme | Pourquoi |
|---|---|---|
| Désambiguïser un texte tronqué ou une abréviation (ex. l'en-tête d'une colonne resserrée) | `title` HTML natif | Coût nul, comportement natif acceptable pour un besoin aussi mineur ; déjà l'usage réel de `EditableTable` (`ui-base.js:348/358`) |
| Expliquer une notion, une règle de calcul, un champ métier (tout ce qui dépasse la simple désambiguïsation) | `FieldHint` (`ui-base.js:186`), généralisé à toutes les vues qui en ont besoin, pas seulement `patrimoine-view.js` | Rendu stylé, cohérent avec la charte, déjà conçu pour ça |

Un `title` qui contient une phrase explicative complète (pas juste un mot tronqué) est un signe qu'il
aurait dû être un `FieldHint` — à corriger au fil de la reprise d'écran, pas listé exhaustivement ici
(120+ occurrences, le détail appartient au backlog du chantier, §15).

### 12.2 Aide en ligne (`help-modal.js`, `help-content.js`)

Le mini-rendu markdown de `help-modal.js:875` (gras/italique/code via `dangerouslySetInnerHTML`)
reste propre à l'aide en ligne — c'est le seul endroit de l'application qui a besoin de texte enrichi
à partir d'une chaîne, et le dupliquer ailleurs serait prématuré tant qu'aucun autre écran n'en a
l'usage. Seule obligation : la couleur codée en dur `#EFEAE0` du style inline du `<code>`
(`help-modal.js:875`) doit devenir `C.panelAlt` (même valeur, conforme au §3.1, juste plus la
dupliquer en hexadécimal).

Les emoji utilisés comme puces (🚀 💡 🎯 ⏳) dans le contenu d'aide restent acceptés **dans ce
contexte précis** (texte éditorial long, pas un composant d'interface) — ils ne sont pas soumis à la
règle d'iconographie du §12.4, qui porte sur les glyphes d'interface (boutons, badges), pas sur la
rédaction du contenu d'aide.

### 12.3 État de chargement et liste vide

Deux composants, toujours rendus avant tout autre contenu de la vue, jamais un écran silencieux :

- `LoadingState` : **toujours rendu à l'intérieur d'`AppLayout`** (le menu latéral reste visible sur les 10 pages, y compris `overview.html`), bloc centré dans la zone de contenu (`minHeight: 260`), texte « Chargement en cours… », couleur `inkSoft`. Aucune page ne doit masquer `AppLayout` ni afficher un texte `"Chargement…"` inline hors `LoadingState`.
- `EmptyState` : même structure, message contextualisé (reprend le réflexe déjà présent dans
  `import-view.js:1668`, `emptyLabel: "Aucune transaction pour ce filtre."`), généralisé à toute
  liste/tableau susceptible d'être vide.

### 12.4 Onglets internes (`TabBar`) et iconographie

Un seul composant `TabBar` reprend exactement le style déjà dupliqué à l'identique dans
`analyse-view.js:1151` et `settings-view.js:684` (`TAB_STYLE`) — c'est la **bonne** apparence
visuelle, déjà conforme à la classe CSS `.nav-tab-btn` (`components.css:196`) qu'elle finira par
rendre inutile (à retirer du CSS une fois `TabBar` en place partout, pour ne pas garder une règle
morte à côté du composant actif). Le système de navigation de `help-modal.js` (liste latérale de
sections, pas une barre horizontale) reste un second patron légitime, propre à un navigateur d'aide
multi-sections — documenté ici comme un choix assumé, pas un oubli à corriger.

Iconographie : l'application n'a pas de bibliothèque d'icônes et n'en a pas besoin pour son volume
actuel de glyphes (`✕`, `▾`, `ⓘ`, `⏳`). Ce document fige la liste existante comme l'inventaire
officiel — un nouveau besoin d'icône réutilise un glyphe déjà en liste avant d'en introduire un
nouveau, et toute introduction d'un nouveau glyphe est actée ici, dans ce tableau :

| Glyphe | Signification figée | Premier usage |
|---|---|---|
| `✕` | Supprimer / fermer | `ui-base.js:412` (`IconBtn`, suppression de ligne) |
| `▾` | Replier / déplier une section | `ui-base.js:298` (`SectionCard` repliable) |
| `ⓘ` | Ouvrir une explication (`FieldHint`) | `ui-base.js:204` |
| `⏳` | Donnée estimée ou en cours, pas encore validée | `analyse-view.js:1545` (contribution en cours), repris pour tout badge « estimé » |

## 13. Accessibilité et mobile — exigences communes aux nouveaux composants partagés

- Focus piégé et restitué (`Modal`, `Drawer`, `ConfirmDialog`) : à l'ouverture, le focus va au
  premier élément interactif ; à la fermeture, il revient au déclencheur. Fermeture possible par
  `Échap` et par clic sur le voile, de façon identique partout (aujourd'hui, seule une partie des
  implémentations actuelles gère `Échap`).
- Rôles ARIA : `role="dialog"` + `aria-modal="true"` pour `Modal`/`Drawer`/`ConfirmDialog`,
  `role="status"` pour `Toast` (annonce non intrusive aux lecteurs d'écran), `role="alert"` pour un
  `Banner` critique.
- Seuil mobile unique : `@media (max-width: 900px)`, déjà utilisé pour la sidebar
  (`layout.css:253`) — tout nouveau comportement « plein écran sous un seuil » (Drawer, Popover)
  réutilise ce même seuil plutôt que d'en introduire un autre.
- `Toggle` (§11.1) porte `role="switch"` et `aria-checked`, pas seulement un style visuel sur une
  case à cocher masquée — sans quoi un lecteur d'écran continue d'annoncer « case à cocher » pour un
  composant qui se présente visuellement comme une bascule.
- `TabBar` (§12.4) porte `role="tablist"` sur le conteneur et `role="tab"` + `aria-selected` sur
  chaque bouton ; la navigation au clavier (flèches gauche/droite pour changer d'onglet) est gérée
  une seule fois dans ce composant, pas réimplémentée par vue.
- `LoadingState` (§12.3) porte `aria-live="polite"` pour être annoncé sans détourner le focus ;
  `EmptyState` n'a pas besoin de `aria-live` (il remplace un contenu déjà présent, pas une mise à
  jour silencieuse).
- Focus visible : déjà couvert globalement (`base.css:36-44`, §1) pour tout `<input>`/`<select>`/
  `<textarea>` et tout `<button>` — aucun composant partagé du §4 ne doit redéfinir `outline` ou le
  masquer ; `Modal`/`Drawer`/`ConfirmDialog` n'ont donc qu'à piéger et restituer le focus (ci-dessus),
  pas à styler son indicateur visuel.

## 14. Gouvernance — éviter que la dispersion ne revienne

- Les composants partagés *nouveaux* du §4 (`Modal`, `Drawer`, `ConfirmDialog`, `ToastProvider`,
  `Popover`, `Banner`, `Button`, `Toggle`, `ProgressBar`, `LoadingState`, `EmptyState`, `TabBar`)
  vivent dans un ou deux fichiers (`view/js/components/overlays.js` pour les 6 premiers,
  `view/js/components/ui-base.js` étendu pour les 6 suivants, puisqu'ils prolongent directement ce
  que ce fichier fait déjà pour `Field`/`EditableTable`/`SectionCard`/`KPI`).
- Une revue de patch qui introduit un nouveau `position: 'fixed'`, un nouveau `window.alert`/
  `window.confirm`, une valeur de rayon/ombre/z-index en dur, une famille, une taille, un poids ou un
  interlignage de police en dur (`fontFamily`/`fontSize`/`fontWeight`/`lineHeight` hors leurs échelles
  du §3.4), ou un `onMouseEnter`/`onMouseLeave`/`opacity`/transition d'état ad hoc en dehors de
  `controlState` (§3.2) doit être refusée par principe, sauf dérogation documentée dans ce fichier
  (cas des rapports imprimables, §9).
- Ce document est mis à jour à chaque fois qu'un nouveau cas d'usage apparaît et ne rentre dans
  aucune des grilles de décision ci-dessus — il ne doit jamais devenir obsolète silencieusement,
  comme cela a pu arriver pour la cohérence visuelle initiale.

## 15. Et après ce document

Ce document ne modifie aucun écran. Il sert de référence au chantier de reprise des écrans
(création des composants partagés du §4, extension de `tokens.js` des §3.2/§3.3/§3.4, puis écran par
écran : remplacement des `window.alert`/`window.confirm`, convergence des largeurs/flous/z-index,
convergence tuile/tableau là où la grille du §6 l'exige, convergence bouton/bascule/jauge/état de
chargement là où les §10 à §12 l'exigent). Ce chantier sera séquencé en patchs indépendants dans un
backlog dédié, sur le même principe que les chantiers RF/VT/DB/SILO déjà en place (voir
`back/doc/architecture/README.md`) — non traité dans ce patch.
