# 29 — Backlog : import des prévisions de Trésorerie dans les opérations en cours

Statut : 🔴 À faire (spécifié le 29 novembre 2026)

## 1. Pourquoi ce document

Le document `28-backlog-provisions-lignes-periodiques.md` listait en PROV-09 un « pré-remplissage
du montant par échéance dans les opérations à venir », marqué comme livré avec le reste du lot.
**Ce pré-remplissage n'a en réalité jamais été implémenté** : seule l'alerte avant échéance
(`PeriodicExpenseDueRule`, dépôt `myfamilybudget-domain-notifications`) a été livrée. Aucune trace
d'un lien entre une charge de Trésorerie et une opération en cours n'existe dans le code actuel.

Ce document reprend ce besoin, l'affine (une synchronisation naïve écraserait les corrections
manuelles de l'utilisateur et ferait disparaître l'historique en cas de suppression de la ligne
source), et le découpe en patchs indépendants aussi petits que possible, chacun livrable seul sans
casser la compilation ni les tests existants. Convention d'identifiants : suite de `PROV-nn`
(dernier identifiant utilisé : PROV-10).

**Action immédiate rattachée à ce document (PROV-11)** : corriger le statut de la ligne PROV-09
dans `28-backlog-provisions-lignes-periodiques.md` pour refléter que seule l'alerte a été livrée,
et renvoyer vers ce document pour le pré-remplissage.

## 2. Principes retenus (à ne pas rouvrir sans en discuter)

- **Périmètre strictement limité aux charges périodiques** (`ChargeModel.dueMonths` non vide),
  à l'exclusion des dépenses ponctuelles (`OneOffExpenseModel`, simples prévisions à faible
  certitude) et des virements vers placements (`TransferModel`). Ce choix n'est pas réexaminé dans
  ce lot.
- **Nouveau champ `certain` sur `ChargeModel`** (booléen, défaut `false`) : seules les charges
  marquées comme telles sont éligibles à l'import. Il s'agit d'un simple indicateur d'éligibilité
  pour ce mécanisme, **pas** d'une taxonomie fixe/fluctuante plus large (cette dernière, évoquée en
  discussion, est explicitement hors périmètre et pourra réutiliser ou remplacer ce champ plus
  tard si elle est décidée).
- **Import explicite, jamais automatique** : un bouton dédié dans la vue Opérations en cours,
  pour le mois affiché, propose les charges éligibles non encore importées ce mois-ci ; l'utilisateur
  sélectionne ligne par ligne avant validation. Rien n'est créé sans action explicite.
- **Exclusion par lien, pas par valeur** : une charge déjà liée à une opération en cours existante
  pour le mois concerné (via `budgetLineId`) n'est plus proposée à l'import, **même si son montant
  ou sa catégorie a changé** depuis l'import. La clé d'exclusion est `(budgetLineId, mois)`, pas
  `budgetLineId` seul, pour couvrir les charges à échéances multiples (ex. deux fois par an).
- **Aucune resynchronisation automatique après import** : une opération importée vit sa vie
  normalement, indépendamment de toute évolution ultérieure de la charge source. Aucun état
  transitoire ni historique de valeurs n'est conservé.
- **« Restaurer » = resupprimer puis réimporter** : il n'y a pas de bouton de restauration dédié.
  Si l'utilisateur supprime une opération importée par erreur, le lien disparaît avec elle et la
  charge redevient proposable à l'import au prochain aperçu.
- **Deux indicateurs calculés à la volée, jamais stockés**, affichés uniquement sur les opérations
  dont l'origine est un import :
  - la charge source a changé (montant ou catégorie différents de l'opération importée) ;
  - la charge source n'existe plus du tout dans Trésorerie.

  Ces indicateurs évitent le réflexe « je supprime et je réimporte alors que la ligne existe
  toujours » (ce qui créerait un doublon au prochain import, le lien étant rompu par la
  suppression).
- **Cycle de vie inchangé une fois rapprochée** : une opération importée suit exactement les mêmes
  règles qu'une opération créée manuellement une fois `status = cleared`. Aucune règle spécifique
  à ajouter ni à distinguer.
- **Date assignée à l'import** : reprise de la convention déjà utilisée en création manuelle dans
  `pending-view.js` — premier jour du mois ciblé, sauf s'il s'agit du mois courant auquel cas la
  date du jour est utilisée. Si un agent constate que ce choix pose un problème fonctionnel en
  l'implémentant, le documenter dans son patch plutôt que de le changer silencieusement.
- **Respect de la séparation multi-dépôts** (`27-strategie-multi-depots-bom-semver.md`) : le calcul
  des charges éligibles à l'import et la détection de dérive/suppression croisent des données de
  deux silos (`ChargeModel` de Trésorerie, `PendingOperationModel` de Bank-Pointage) — cette
  composition vit donc exclusivement côté intégrateur (`MyFamilyBudget`), jamais dans un dépôt
  satellite, à l'image de ce que font déjà `AnalyseInputFactory`/`PointageInputFactory`.
- Le format de stockage exact des nouveaux champs (`certain`, `origin`) — colonne simple, valeur
  par défaut en migration — est laissé au choix de l'agent qui traite le patch correspondant, à
  documenter dans son patch (même liberté que celle laissée pour `dueMonths` en PROV-01).
- **Tout commit livrant un patch de ce backlog respecte la convention [Conventional Commits]
  (https://www.conventionalcommits.org/)** : type (`feat`, `fix`, `docs`, `test`, `chore`...) +
  périmètre entre parenthèses + résumé court à l'impératif, corps optionnel pour le détail. Exemple
  pour PROV-12 : `feat(tresorerie): ajouter le champ certain sur les charges periodiques`.

## 3. Backlog

| ID | Patch | Dépôt | Dépend de | Bloque | Statut |
|---|---|---|---|---|---|
| PROV-11 | Ce document + correction du statut de PROV-09 dans `28-backlog-provisions-lignes-periodiques.md` (le pré-remplissage n'a pas été livré, seule l'alerte l'a été) | MyFamilyBudget | — | PROV-12 à PROV-23 | À faire |
| PROV-12 | Trésorerie : `ChargeModel` + entité JPA + migration : nouveau champ `certain` (booléen, défaut `false`) ; constructeur rétro-compatible conservé (même pattern que `dueMonths` en PROV-01) | myfamilybudget-domain-treasury | PROV-11 | PROV-13, PROV-17 | À faire |
| PROV-13 | Intégrateur : contrat OpenAPI des charges + mapper Trésorerie étendus avec `certain` | MyFamilyBudget | PROV-12 | PROV-14 | À faire |
| PROV-14 | Front, vue Trésorerie : case à cocher « certain » par charge périodique, persistée via PROV-13 | MyFamilyBudget | PROV-13 | — | À faire |
| PROV-15 | Bank-Pointage : `PendingOperationModel` + entité JPA + migration : nouveau champ `origin` (chaîne, défaut `"manual"`) ; constructeur rétro-compatible conservé | myfamilybudget-domain-bank-pointage | PROV-11 | PROV-16, PROV-17 | À faire |
| PROV-16 | Intégrateur : contrat OpenAPI des opérations en cours + mapper étendus avec `origin` (exposition en lecture seule, aucune création avec `origin = treasury-import` à ce stade) | MyFamilyBudget | PROV-15 | PROV-20 | À faire |
| PROV-17 | Intégrateur : service de composition (lit `BudgetReader.getCharges()` + les opérations en cours existantes) calculant, pour un mois donné, les charges éligibles à l'import : `certain = true`, mois présent dans `dueMonths`, pas déjà liée à une opération `origin = treasury-import` pour ce couple (charge, mois) ; logique pure, testée unitairement, pas encore exposée en REST | MyFamilyBudget | PROV-12, PROV-15 | PROV-18, PROV-19 | À faire |
| PROV-18 | Intégrateur : endpoint REST (lecture) « aperçu des prévisions importables pour un mois » ; contrat OpenAPI + contrôleur, câblé sur PROV-17 | MyFamilyBudget | PROV-17 | PROV-21 | À faire |
| PROV-19 | Intégrateur : endpoint REST (écriture) « import des lignes sélectionnées » : crée une opération en cours par charge sélectionnée (`origin = treasury-import`, `budgetLineId` = id de la charge, montant/catégorie copiés depuis la charge à l'instant T, date = 1er jour du mois ciblé ou date du jour si mois courant) ; réutilise la logique d'exclusion de PROV-17 pour refuser une charge déjà importée ce mois-ci ; contrat OpenAPI + contrôleur | MyFamilyBudget | PROV-15, PROV-17 | PROV-21 | À faire |
| PROV-20 | Intégrateur : calcul des deux indicateurs (« charge source modifiée » / « charge source supprimée ») pour les opérations `origin = treasury-import`, exposés en lecture seule dans la réponse REST existante des opérations en cours | MyFamilyBudget | PROV-12, PROV-16 | PROV-22 | À faire |
| PROV-21 | Front, vue Opérations en cours : bouton « Importer les prévisions » (mois affiché) + modale d'aperçu avec sélection ligne par ligne ; appelle les endpoints de PROV-18 et PROV-19 | MyFamilyBudget | PROV-18, PROV-19 | — | À faire |
| PROV-22 | Front, vue Opérations en cours : repères visuels — distinction des opérations `origin = treasury-import` (couleur/pastille dédiée, indépendante du `type` cb/virement/prélèvement/autre déjà existant) + alerte visuelle distincte pour les deux indicateurs de PROV-20 | MyFamilyBudget | PROV-20, PROV-21 | — | À faire |
| PROV-23 | Vidéos de formation (`scripts/videos/`) impactées par la case « certain » (Trésorerie) et le nouveau bouton/modale (Opérations en cours) : lister les scripts à ajuster, ceux obsolètes et ceux manquants (avec entrée `run.js`), et soumettre la liste à l'utilisateur avant toute action (même consigne que PROV-10) | MyFamilyBudget | PROV-14, PROV-22 | — | À faire |

## 4. Ordre conseillé

Deux chemins indépendants peuvent démarrer en parallèle juste après PROV-11 :
- Chemin « certain » : PROV-12 → PROV-13 → PROV-14.
- Chemin « origin » : PROV-15 → PROV-16.

Ces deux chemins convergent en PROV-17 (qui a besoin des deux champs côté modèles Java, sans avoir
besoin que PROV-13/PROV-16 soient livrés — ces deux patchs n'exposent que le contrat REST, pas
nécessaire à PROV-17 qui travaille directement sur `ChargeModel`/`PendingOperationModel`). Ensuite :
PROV-17 → PROV-18 et PROV-19 (parallélisables entre eux) → PROV-21. Séparément, PROV-20 ne dépend
que de PROV-12 et PROV-16 (peut donc être traité dès que ces deux-là sont livrés, sans attendre
PROV-17/18/19, même si son utilité ne se voit qu'une fois un import réellement possible). PROV-22
clôt le volet front et dépend de PROV-20 et PROV-21. PROV-23 ne peut être traité qu'une fois les
écrans concernés stabilisés (PROV-14 et PROV-22 livrés).

## 5. Points ouverts

- Libellé exact et emplacement de la case à cocher « certain » dans la vue Trésorerie (PROV-14) :
  à proposer par l'agent qui traite ce patch, en cohérence avec le reste du tableau des charges.
- `type` par défaut de l'opération créée en PROV-19 (`cb`, `virement`, `prelevement`, `autre`) :
  ce backlog ne tranche pas. Le plus cohérent avec l'usage bancaire réel (prélèvement automatique
  pour un crédit, une assurance...) serait `prelevement`, mais cela reste à confirmer avant
  d'écrire le contrat REST, pour éviter un renommage a posteriori.
- PROV-23 ne présuppose pas de liste définitive de scripts à ajuster/créer/supprimer, à l'image de
  la même réserve faite pour PROV-10.
- Si la taxonomie fixe/fluctuante plus large évoquée en discussion est un jour décidée, elle devra
  documenter explicitement si elle remplace ou complète le champ `certain` introduit en PROV-12,
  pour éviter deux champs concurrents.
