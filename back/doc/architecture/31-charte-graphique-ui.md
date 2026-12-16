# 31 — Charte graphique UI : rationaliser popups, tiroirs, alertes, tableaux et tuiles

Statut : 🟡 à valider

Périmètre : exclusivement le front-end `view/` (vanilla JS + React, sans build). Aucun changement
back-end. Ce document ne modifie aucun écran : il fixe les règles qui serviront ensuite à les
reprendre un par un (chantier séparé, voir §12).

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

Constat transverse : la quasi-totalité de l'interface est rendue en React avec des styles inline
(`style={{...}}`), pas en CSS. Les tokens de couleur existent déjà et sont globalement bien
respectés côté JS (`tokens.js`, objet `C`, repris en fallback partout : `C.pine || "#2F5D50"`).
En revanche, **aucun token équivalent n'existe pour les rayons, ombres, z-index, largeurs figées,
flous et durées d'animation** : chaque écran les invente localement, au pixel près, ce qui explique
la dispersion ci-dessus bien plus qu'un manque de rigueur ponctuel.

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
   `window.prompt` sont interdits en dehors des deux rapports imprimables (§10, cas particulier).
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
| Information neutre / système | `navy` (+ `navyDark`, `navyLight`, `navyTextMuted`, `navyTextSubtle`) | bandeau système, toast neutre (information pure, aucun jugement positif/négatif) |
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
```

Ces constantes seront exportées par `tokens.js` au même titre que `C`, pour que chaque composant
partagé (§4) les consomme au lieu de recopier un chiffre. La valeur numérique ci-dessus pour chaque
token a été choisie en reprenant, à chaque fois que c'était possible, **la valeur déjà la plus
fréquente dans le code existant** plutôt qu'une valeur arbitraire (ex. `blur(3px)`, largeur de
tiroir 560px, voile `.55` proche de la moyenne des `.4/.45/.5/.65` relevés) — pour limiter l'écart
visuel perçu par l'utilisateur au moment de la reprise des écrans.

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

`SectionCard` et `KPI` (`ui-base.js`) sont déjà corrects et uniques — rien à changer, ils servent de
patron de référence pour la manière de livrer un composant partagé (tokens en fallback, une seule
implémentation, consommé par toutes les vues).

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
— voir §10.

## 6. Liste d'entités : tuile ou tableau ?

Grille de décision, à appliquer sans exception à toute nouvelle liste de données :

| Critère | Tuile (card) | Tableau (`EditableTable`) |
|---|---|---|
| Nombre de champs par élément | ≤ 4-5, avec un champ dominant (ex. libellé + montant) mis en avant visuellement | > 5, tous de poids comparable |
| Densité attendue | L'utilisateur regarde 2 à 10 éléments à la fois, en profondeur | L'utilisateur scanne ou compare 10+ lignes rapidement |
| Actions disponibles par élément | Plusieurs actions riches (voir détail, simuler, supprimer, dupliquer…) justifiant un tiroir de détail par élément | Une ou deux actions simples (modifier une cellule, supprimer la ligne) |
| Hétérogénéité des éléments | Les éléments diffèrent fortement entre eux (ex. un prêt amortissable vs un prêt in fine) | Les éléments sont structurellement identiques (mêmes colonnes pour tous) |

Application rétroactive (à traiter dans le chantier de reprise, §12, pas ici) : les prêts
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
consommé par toutes les vues qui utilisaient `window.alert()` à la place (§1).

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

## 10. Accessibilité et mobile — exigences communes aux nouveaux composants partagés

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

## 11. Gouvernance — éviter que la dispersion ne revienne

- Les 7 composants partagés du §4 vivent dans un seul fichier (`view/js/components/overlays.js`,
  à créer), au même titre que `ui-base.js` pour les formulaires/tableaux/cartes.
- Une revue de patch qui introduit un nouveau `position: 'fixed'`, un nouveau `window.alert`/
  `window.confirm`, ou une valeur de rayon/ombre/z-index en dur doit être refusée par principe,
  sauf dérogation documentée dans ce fichier (cas des rapports imprimables, §9).
- Ce document est mis à jour à chaque fois qu'un nouveau cas d'usage apparaît et ne rentre dans
  aucune des grilles de décision ci-dessus — il ne doit jamais devenir obsolète silencieusement,
  comme cela a pu arriver pour la cohérence visuelle initiale.

## 12. Et après ce document

Ce document ne modifie aucun écran. Il sert de référence au chantier de reprise des écrans
(création des composants partagés du §4, extension de `tokens.js` du §3.2, puis écran par écran :
remplacement des `window.alert`/`window.confirm`, convergence des largeurs/flous/z-index,
convergence tuile/tableau là où la grille du §6 l'exige). Ce chantier sera séquencé en patchs
indépendants dans un backlog dédié, sur le même principe que les chantiers RF/VT/DB/SILO déjà en
place (voir `back/doc/architecture/README.md`) — non traité dans ce patch.
