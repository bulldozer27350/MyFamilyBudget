# Changelog — MyFamilyBudget

Toutes les évolutions notables de ce dépôt sont documentées dans ce fichier,
régénéré automatiquement par [git-cliff](https://git-cliff.org/) à partir des
messages de commit ([Conventional Commits](https://www.conventionalcommits.org/fr/),
voir `CONTRIBUTING.md`). Pour le résumé rédigé à la main par version
(type de release, rétro-compatibilité), voir `release-note.md`. Pour les
versions des 11 silos satellites intégrés dans chaque release, voir
`release-manifest.yaml` (joint à la GitHub Release) et `VERSIONS.md`.

## [0.3.0] - 2026-12-13

### Ajouté

- Panneau de pointage sticky et tableau compact en edition (02b5f4f)

- Effet ascenseur pour le panneau de pointage (3d54bb9)

- Tiroir d'edition pour les charges recurrentes (9aa748f)

- Grille de mois et interrupteur dans le tiroir des charges (4b2adeb)

- Ajouter la mensualite d'un pret au tableau de tresorerie (df7c27a)

- Charger ./.env en distribution portable (hors Docker) (29797b9)

- Integrate bank connection, hot reconfiguration, sync settings and UI (EB-04 to EB-08) (4d11c70)

- Auto-redirect callbacks to Settings and guide initial Control Panel activation (758fb6f)

- Add 3-step guided flow, security details, connection test and reset (04b988e)

- Add Enable Banking tutorial and update training videos for recent UI changes (1590cc0)


### Autres

- Orchestration release : mise a jour du BOM / version applicative (a1b2d80)

- Orchestration release : mise a jour du BOM / version applicative (c67a5ce)

- Backlog EB-xx - integration Enable Banking dans les Settings MFB (8fff473)

- Orchestration release : mise a jour du BOM / version applicative (0c63989)


### Build

- Update bank-pointage.version to 2.0.0-SNAPSHOT (805deda)

- Bump l'application vers 0.3.0 et aligner la propriete revision (e7b1d0c)

- Aligner les versions satellites pour la release 0.3.0 (fc599dc)


### Corrigé

- Exclure les opérations ignorées de la vue mensuelle des opérations en cours (ea42386)

- Ancrer le panneau de pointage en position fixed (e1d262e)

- Adapter VT-210 Tresorerie au ChargesPanel sans <input> pour le libelle (b347de0)

- Ajouter le server GitHub Packages manquant pour domain-bank-connection (3e5785b)

- Render BankConnectionTab outside notifications fragment (7d1ed6d)

- Prevent duplicate application registration and clarify Control Panel login step (98843dd)

- Add secondary HTTPS Tomcat connector on 8443 for bank consent callback (6d3a769)

- Display 2s confirmation page before callback redirect (66ed4b8)

- Une charge certaine sans dueMonths est eligible chaque mois (2214a11)


### Divers

- Changement pour 0.2.2-SNAPSHOT (47c508f)


### Documentation

- Met a jour CHANGELOG.md (v0.2.1) [skip ci] (2398e9f)

- Ajouter la section 0.3.0 (integration Enable Banking et correctif charges certaines) (e249494)


### Intégration continue

- Add bank-connection satellite support to release workflows (21ff594)


### Performance

- Ecrire uniquement le mois modifie lors d'un pointage (ec1b6a5)


## [0.2.1] - 2026-12-07

### Autres

- Orchestration release : mise a jour du BOM / version applicative (384c354)


### Documentation

- Met a jour CHANGELOG.md (v0.2.0) [skip ci] (7788871)


## [0.2.0] - 2026-12-07

### Ajouté

- Source le corps de la GitHub Release depuis release-note.md (86eeabb)

- Affiche les notes de version dans l'application (f3d4682)

- Propagate dueMonths across application layer and bump satellite dependencies (PROV-02, PROV-03) (9021362)

- Validation dueMonths et edition dans la vue tresorerie (PROV-02) (7d8a868)

- Endpoint de bascule de provision et vue pointage (PROV-05, PROV-06) (bd7a85e)

- Suivi des provisions periodiques dans l'API et la vue analyse (PROV-08) (14d75d3)

- Alerte avant echeance periodique et pre-remplissage operations a venir (PROV-09) (1785fbd)

- Mise a jour des scenarios et integration de la video 2.9 sur les provisions (PROV-10) (b342662)

- Vue matricielle provisions - mois en colonnes, charges en lignes, navigation, cumul et texte explicatif (0b9e1d3)

- Etendre le contrat OpenAPI des charges avec certain (PROV-13) (f8ffa84)

- Case a cocher certain par charge periodique (PROV-14) (972e5fd)

- Exposer l'origine d'une operation en attente en lecture seule (PROV-16) (f17d017)

- Composer les charges eligibles a l'import dans les operations en cours (PROV-17) (de690d1)

- Exposer l'apercu des previsions importables pour un mois (PROV-18) (633c9ae)

- Importer les previsions selectionnees dans les operations en cours (PROV-19) (db5a180)

- Exposer les indicateurs de derive des previsions importees (PROV-20) (2dc07ca)

- Ajoute le bouton d'import des prévisions dans les opérations en cours (b944e1f)

- Ajouter les reperes visuels des operations importees (PROV-22) (35183b5)

- Adapter les scripts de formation a la case certaine et a l'import des previsions (PROV-23) (91c65e2)

- Étendre le filtre serveur des transactions à la date, au montant et à la catégorie (8968be8)


### Autres

- Passage en 0.2.0-SNAPSHOT pour préparer les autres développements (d634322)

- Pointage : fiabiliser le rapprochement automatique et la déliaison manuelle (10eda0a)

- Notification de mise a jour disponible (distribution portable) + sauvegarde H2 avant telechargement (a0d7ac8)

- Factoriser le numéro de version du dépôt (1ed75a2)

- Backlog PROV-xx - provisionnement des lignes budgetaires periodiques (0b73748)

- Backlog PROV-10 - ajustement des videos de formation (4ea288d)

- Orchestration release : mise a jour du BOM / version applicative (c6d51aa)


### Build

- Ajoute la configuration git-cliff (REL-040) (a8fece3)


### Corrigé

- Ajoute /pending-operations/unlink au bundle racine (5024838)

- Resout ${revision} avant de valider le SemVer des poms (c639fc3)

- Resolve Spring context injection by disambiguating constructors with @Autowired and Optional (4330dea)

- Map dueMonthsDisplay->dueMonths to prevent HTTP 400 on charge update (703a217)

- Prendre en compte les provisions cochees dans Pointage (dc73105)

- Ne pas mettre en file d'attente les erreurs HTTP 4xx et valider dueMonths avant envoi (20f4910)

- Revert changing treasury dependency version (161188c)

- Revenir a des schemas libres pour getTreasuryImportPreview/importTreasuryCharges (3393d55)

- Mettre a jour la taille attendue de TresorerieLineField (31 -> 32) (124e149)

- Notifier la resynchronisation serveur apres ecriture Tresorerie (879a236)

- Rendre les cases a cocher du composant Field optimistes (c7afecb)

- Appliquer la recherche de libellé avant la pagination des transactions bancaires (a1e0e52)

- **[Changement non rétrocompatible]** Trier les transactions côté serveur, avant la pagination (f570508)

- Committer CHANGELOG.md des sa premiere generation (542b29d)


### Divers

- Ne plus versionner scripts/videos/output" -m "scripts/videos/output/ est le dossier de travail du generateur de videos de formation (recorder.js le recree automatiquement si besoin) et duplique view/videos/, le seul dossier reellement servi par l'application (voir help-modal.js / help-content.js) et copie dans l'image Docker. (e16055f)


### Documentation

- Documente la convention Conventional Commits (REL-020) (c8e5d56)

- Mise a jour du backlog 28 et des release notes (PROV-02, 05, 06, 08) (288dfed)

- Ajout d'une specification pour l'import d'opérations à venir à partir des charges de Trésorerie. (6b7dbe4)

- Corriger le statut de PROV-09 dans le backlog 28 (8f7e772)

- Ajouter la section 0.0.2 (aucun changement fonctionnel) (7d1686e)


### Intégration continue

- Valide les messages de commit sur les push de branches de travail (REL-020) (434c078)

- Genere et publie CHANGELOG.md a chaque release (REL-040) (16e291c)

- Affiche la suggestion de version REL-050 dans release-orchestrator.yml (REL-060) (ab7bac0)

- Calcule et affiche le plan de prochaine version des silos en mode auto (REL-070) (7ce2fde)

- Afficher le résumé Maven par module dans build-and-push (94139e2)

- Ajouter le serveur mfb-packages manquant dans settings.xml (ef4265b)

- Reutiliser le jar deja compile par build-and-test dans build-and-push (c0190bb)


### Modifié

- Deplacer la charge certaine dans la narration et corriger les doublons (68edaf1)

- Integrer la charge certaine dans le fil narre, sans preparation cachee (a2df2b1)

- Integrer la charge certaine dans le fil narre, sans preparation cachee (32fe9ea)


## [0.1.0] - 2026-11-22

### Autres

- Aide en ligne : ajouter un onglet « Premiers pas » (mini-formation import/catégories/recherche/pointage) (4c0dd09)

- Passage en SNAPSHOT pour continuer les développements (98b1499)

- Export JSON (Sauvegarde) n'exportait que les données locales (localStorage), pas la base (0da2267)

- Import bancaire : UI pour libellé/crédit/débit répartis sur plusieurs colonnes (79695d5)

- Import bancaire : optimise l'affichage de catégorisation des transactions (3e0bde2)

- Banque/Pointage : implémentation de la migration JSON -> relationnel (étape 2/5) (d789365)

- Banque/Pointage : adaptation des tests a la bascule relationnelle de JpaBankStore (etape 3/5) (ea7eec8)

- Banque/Pointage : endpoint de lecture paginee/filtree des transactions (etape 4/5) (741eb34)

- Banque/Pointage : intégration front-end et correction de la route paginée (étape 4/5) (c36d9db)

- Bootstrap : corrections tests bank-import et migration relationnelle (etapes 2 a 4) (755bfa2)

- Fixing E2E tests (7ac315b)

- Bootstrap : alignement de la migration relationnelle sur la colonne 'matching_month' (9a363de)

- Ajout de vidéos de formation de l'outil (865ba0c)

- Reprendre le lecteur vidéo pour améliorer le rendu (2d454f8)

- Orchestration release : mise a jour du BOM / version applicative (75c5686)


## [0.0.1] - 2026-11-07

### Ajouté

- Improve tax calculation and display logic (a73b46e)

- Add API support for pending operations (f0739e5)

- Implement Pointage service and API integration (6190e61)

- Add Analyse service and update view (2689ec9)

- Add OpenAPI specification for backend API (30c71d0)

- Structure application in view directory (724dd48)

- Structure application in view directory (16b3b6e)

- Initialize Spring Boot backend structure (77c054f)

- Add internal data models for budget system (e86838e)

- Add treasury data structures and mapping (1e93c0f)

- Implement full budget data management (ebf3235)

- Add wealth management support (07ee960)

- Add retirement projection models and service (21665dd)

- Implement tax calculation engine (57f845e)

- Add support for asset categories (7ca8385)

- Implement bank statement import logic (528b28c)

- Implement OperationsEnCoursApi service (f69715a)

- Add pointage domain models and calculator (10522f6)

- Implement budget analysis service and calculator (03546a8)

- Bascule des 10 silos extraits vers GitHub Packages (etapes G-I) (1cf7c77)


### Autres

- First commit (eadcec5)

- Facade asynchrone (Strangler Fig) pour la Vue d'ensemble (4d8d61d)

- Facade asynchrone (Strangler Fig) pour la Vue Trésorerie et Patrimoine (d7bd664)

- Facade asynchrone (Strangler Fig) pour la Vue Retraite (657c4dc)

- Facade asynchrone (Strangler Fig) pour la Vue Impots (4547887)

- Facade asynchrone (Strangler Fig) pour la Vue Parameters (cd42d75)

- Facade asynchrone (Strangler Fig) pour la Vue Imports de données bancaires (8dbfb74)

- Fix bug sur impots et ajout de KPI sur cette même page (31be797)

- Gitignore (cdb1237)

- Fix files organization and openapi mistake (1716491)

- Remove accents (255d3b9)

- Fix some compilations errors and clean code (17be4da)

- Adjust code to be conform with openapi endpoints (7051313)

- Change Dto usage to POJO usage (b3c4b26)

- Fix test compilation (22f7c63)

- Reorganize imports (a8629b8)

- Fixing imports (f9d6a48)

- Fix some problems (dcf2287)

- Fix some compilation errors (11e475e)

- Initialize exchange data for analyse api implementation (eb49b97)

- [DO NOT COMPILE]Fix some compilation failure (e82fcb6)

- Plug api.js to springboot server (e8613ad)

- Configure server url and port (1981f93)

- Add E2E front/Back tests (1502e41)

- Some first tests to validate integration (c58894c)

- Améliore l'import de CB en cours (d5670b7)

- Visualisation des encours provenant du json initial et du csv importé (depuis la banque - encours cb) (67fc0a0)

- Capacité de ventilation d'une dépense vers plusieurs catégories (67ba7b8)

- Mise en place d'une persistance h2 (0634f27)

- Centraliser l'adresse ip du serveur (7f61deb)

- Import en cours CB - Corrige le changement d'état lors du merge (546d41a)

- Travail sur la distribution (5348a3e)

- Layout pour mobile (90a82a4)

- Reprise de la vue mobile (0c1f8f2)

- Ajoute la capacité à importer des fichiers excel en plus des csv (e7a1db3)

- Commencer la persistance des prêts (b4a27bd)

- Mise en place persitance (suite...) (eca81cb)

- Appliquer les patchs du rapport pdf (ecd7803)

- Mise à jour du gitignore (faabe5d)

- Terminer la gestion de la persistance (a286e84)

- Corrige la lecture de la base de données non lue au démarrage sur plusieurs pages (de5f574)

- Ajout d'une documentation technique (1683331)

- Mvn spring-boot:run -Dspring-boot.run.profiles=docker (fd91f02)

- Passage à docker (184a750)

- Correctifs sur la gestion des prêts (90a507b)

- Permet une mise à jour manuelle des prêts à partir des informations saisies (203bfbb)

- Passe la gestion des crédits en automatiques : la vue d'ensemble et l'export pdf font le calcul du CRD pour mettre à jour le passif (0379854)

- Corrige le flux annuel net (25501b4)

- Correction de la page Analyse : les données étaient récupérées par le fallback JS et pas par le serveur springboot (d7a946b)

- Ajoute la capacité d'affectation à une ligne budgétaire depuis la vue des "en cours" (pending) (9f61c0f)

- Ajout d'une section filtre personnalisé dans l'analyse (c61fa42)

- Recâblage du calcul (vue analyse) vers le serveur java plutôt que sur le front JS (d7f50a8)

- Exemple de fichier .env (le vrai fichier .env est dans le .gitignore et ne doit pas être commité car il contient des secrets) (ce38fa2)

- Mise en place mini-serveur (4d8d438)

- Corrige des soucis sql et de chemins suite premiers essais serveur (9680fa6)

- Phase 1 du correctifs d'import (b8a31f2)

- Phase 2 du correctifs d'import (b216da4)

- Phase 3 du correctifs d'import (ed82474)

- Phase 4 des correctifs d'import (ad18edb)

- [DO NOT COMPILE] phase 5 des correctifs d'import (7756903)

- Phase 5 des correctifs d'import (a44e184)

- Corriger la catégorisation perdue lors du pointage d'une opération en attente (fd58ece)

- Résoud le soucis de doublons lors du rapprochement entre opération en attente et opération bancaire. (1e2005b)

- Applique le même debounce que Field (ui-base.js) aux champs texte/nombre/date de la vue Paramètres (51d1d83)

- Fixe le soucis des retraites qui n'appellaient pas le back pour récupérer les données => inutilisables sur le téléphone (6e459a3)

- Mise en place du service de déploiement continu (774e236)

- Corrections des tests playwright (929f710)

- Corrections des tests playwright (f6faa42)

- Update docker-compose.prod.yml (c509cc8)

- Update .env.example (d050451)

- Afficher le numéro de version dans le menu (041e61b)

- Afficher le numéro de version dans le menu (version mobile) (61ecfe1)

- Correctif sur la page retraite (749af42)

- Compilation error fixture (6360a5d)

- Update watchtower image to nickfedor/watchtower (ba32a4e)

- Apply patch: 0001-offline-sync-phase1-core.patch via AutoPatcher (cf6a71d)

- Apply patch: 0002-offline-sync-phase2-api-wiring.patch via AutoPatcher (7b54caf)

- Apply patch: 0003-offline-sync-phase2b-bankimport-pending.patch via AutoPatcher (f9f4a35)

- Apply patch: 0004-offline-sync-phase3-ui.patch via AutoPatcher (ec12adc)

- Apply patch: 0007-disable-watchtower-rolling-restart.patch via AutoPatcher (c21e557)

- Apply patch: widen-main-content.patch via AutoPatcher (bc49037)

- Apply patch: fix-retraite-persistence-et-sync-impots.patch via AutoPatcher (a27b01f)

- Correction boucle infinie - lenteur extrêmes (e0c23f9)

- Bon, elles vont se persister ces données de retraite ou pas ?! (ead2419)

- Soucis de transaction : deux entités lazy ne peuvent se rejoindre en dehors d'une même transaction car elles sont chacune attachées à leur propre transaction. (ce5ab3f)

- SweepEnabled/cashCeiling/cashFloor absents de la réponse GET /settings (ccaef57)

- Ajoute l'historique des placements et la fenêtre d'évolution (réel + 3 projections) (cbcf47c)

- Persiste l'historique des placements cote back-end et branche l'euros constants sur la vue principale (72241e8)

- Fix une erreur de compilation (date vs String) (0e202d5)

- "value" est un mot réservé en sql, il faut maper cette valeur vers un champ ayant un autre nom (2de7870)

- Premiers fichiers pour faire du kubernetes (a5ffe1f)

- Mise à jour du fichier Readme (9852724)

- On lui dit de prendre la dernière et pas la dernière version stable (il prenait la 1.4) (9978181)

- Permet de "tuer" une instance proprement à réception d'un SIGKILL envoyé par k8s lors du changement de pod (211f1b6)

- Suppression de la saisie dans l'édition de la carte de placement : uniquement disponible dans la partie grapique sur l'historique (8d375a5)

- Suppression de la saisie dans l'édition de la carte de placement : uniquement disponible dans la partie grapique sur l'historique (90ce53b)

- Portage du système de pause vers le java (dcbca2c)

- Tentative de correction de virements automatiques en cas de tension sur le compte courant (a6cb96e)

- Apply patch: savings-account-edit-fix.patch via AutoPatcher (31d73ce)

- Accélère la compilation CI/CD (396e14b)

- La première tentative d'amélioration de CI n'était pas tellement concluante, donc on réessaie. (0e03880)

- Harmoniser l'utilisation des reglages effectifs (getEffectiveSettings) (1c69f2a)

- Retour arrière sur la CI : le changement du Dockerfile rend l'usage hyper lent sur l'appli. (152d7af)

- Revert "Retour arrière sur la CI : le changement du Dockerfile rend l'usage hyper lent sur l'appli." (cab9010)

- Points 1 et 3 du plan de mitigation architectural (3d222ea)

- Point 2 du plan de mitigation : gestion d'erreurs centralisée (fb954e6)

- Point 5 (complément) + point 6 incrément 1 : verrouillage complet + extraction BudgetPersistenceGateway (1f12d9d)

- Point 6 (God Class PersistenceManager), incrément 2/3 : extraction BudgetCacheStore (671ce00)

- Point 6 (God Class PersistenceManager), incrément 3/3 : extraction BudgetMutationService (ca48bc8)

- Amélioration de la maintenabilité du code java (ce01233)

- Amélioration de la maintenabilité du code java (c551b4d)

- Point 8 du plan de mitigation : Fusion controller / logique métier (*ServiceImpl = @RestController + calculs) (e0f8ec6)

- Correction d'import et mise à jour du plan de mitigation (8866f6d)

- Ajout d'outillage pour comprendre le fonctionnement des versements automatiques (3c1e73c)

- Inverse l'ordre de ponction du sweep par rapport à l'ordre de versement (2e399ec)

- Ajout d'un seuil d'alerte pour le compte courant (fc7a66c)

- Apply patch: 0001-pointage-tables-collapsibles-tri-desc.patch via AutoPatcher (36e80c1)

- Apply patch: 0002-diagnostic-budgetaire.patch via AutoPatcher (29e4d80)

- Apply patch: 0003-Objectif reallocation (4bbacff)

- Apply patch: 0004-fiscal-prets.patch via AutoPatcher (de1449f)

- Analyse des taux sur api distantes (91cf14e)

- Configuration des attributs (1a7013f)

- Apply patch: 0007-analyse-prets-remboursement-renegociation.patch via AutoPatcher (5a05ea8)

- Patch 0008 : Analyse prêts paramètres configurables (5c89dd9)

- Patch 0009 : taux marche bce banque de france (2ccd770)

- Patch 0010: front analyse prêts (eb728d6)

- Patch 0011 : placement suggestions taux (465627d)

- Patch 0012 : precision des colonnes de taux (prets, placements, immobilier) (0a27a39)

- Patch 0013 : taux de rendement des placements saisis en pourcentage (f75b7c4)

- Patch 0014 : transmettre MYFAMILYBUDGET_BDF_API_KEY au conteneur app (6b997cf)

- Patch 0015 : informations du contrat bancaire d'un pret (capital emprunte, nombre d'echeances, fin de mensualite lissee) (1f59aed)

- Patch 0016 : moteur de tableau d'amortissement et rapport PDF imprimable (c2f814a)

- Patch 0017 : cartes de prets, tiroir d'edition du contrat bancaire et export du tableau d'amortissement (8ec0bd9)

- Patch 0018 : rafraichissement automatique apres ajout/suppression/import/reinitialisation, controle du releve sans doublon avec diagnostic de decalage (854fe09)

- Patch 0019 : projections du CRD alignees sur la mensualite lissee (palier) (81e0055)

- Patch 0020 : recalage du tableau sur le releve (premiere echeance, reliquat final) et suggestion d'une echeance de reliquat (7a5bdca)

- Patch 0021 : analyse des prets cote serveur alignee sur la mensualite lissee (palier) (f15993a)

- Patch 0022 : simulation d'un remboursement anticipe partiel (duree ou mensualite reduite) et export du tableau simule (7c84592)

- Patch 0023 : export CSV du tableau d'amortissement (Excel francais), tableau simule compris (9156aaa)

- Patch 0001 : objectifs allocation partielle (d09b737)

- Patch 0012 : objectifs allocation multi-comptes (3e32753)

- Apply patch: 0013-objectifs-calculations-multi-comptes.patch via AutoPatcher (3535379)

- Apply patch: 0014-objectifs-cartes-tiroir.patch via AutoPatcher (e30017e)

- Ajout du script de synchronisation Enable Banking -> import bancaire (68cce65)

- Apply patch: 0014-enable-banking-java.patch via AutoPatcher (28f2af5)

- [FIX] Apply patch: 0014-enable-banking-java.patch via AutoPatcher (8e50210)

- Gestion des objectifs : ajouts de KPI dans le header (c3d4b01)

- Apply patch: 0016-notifications-backend-core.patch via AutoPatcher (5cc7a84)

- [FIX] Apply patch: 0016-notifications-backend-core.patch via AutoPatcher (c1cd760)

- Apply patch: 0017-settings-onglets-general-notifications.patch via AutoPatcher (3e3bd10)

- Apply patch: 0018-fix-balance-floor-compte-courant.patch via AutoPatcher (42f2016)

- Apply patch: 0019-notifications-onglet-et-push-navigateur.patch via AutoPatcher (cff94bd)

- Ajout du bouton vérifier les notifications (2929b01)

- Notifications : ajout d'une plage silencieuse (b4a8e33)

- Consolidation de la reflexion BudgetDataModel en documents validables (7492155)

- Backlog de patchs ordonne pour agents (RF-000 a RF-D00) (c603c59)

- Tests de caracterisation pour /analyse/prets et /analyse/prets/parametres (ad93b65)

- Garde-fou ArchUnit minimal (calculation ne depend pas de BudgetDataModel) (f376555)

- Add retirement calculation contracts and input factory (58901d5)

- Fiscalite - Contrats (version large) (d7d77fc)

- Tentative de FIX de problème de compilation sur une dépendance Archunit (45ddbae)

- Real fix (bd44917)

- Retraite - Moteur centralise (14aefd2)

- RF-201 (72a2872)

- Fix RF-201 (c0f462d)

- Retraite - Brancher Tresorerie et Overview sur le moteur unique (ebf6c7d)

- Statut En attente de réponse (a42b282)

- Retraite - Tests de composant + garde-fou (3268b2d)

- Patrimoine - Contrats (+ statut RF-201 constate merge) (9d275b7)

- Fiscalite - Reduction (sortie de findEarliestYear et de la projection retraite) (da7de2a)

- Fiscalite - Tests de composant + garde-fou (6dbb73b)

- Pointage - Contrats (1a6e4f2)

- Statut passe a En attente de réponse (030dade)

- Objectifs - Contrat et ownership des settings (42264c4)

- Prets - Contrats (88e8e2f)

- Pointage - Branchement (3c9afdb)

- Pointage - Tests de composant + garde-fou (6353aad)

- Doc 08: proposition d'evolution du contrat AnalyseInput (RF-600 bloque) (984b917)

- Notifications - Contrats (trois entrees distinctes) (8899457)

- Prets - Branchement (ba6cae5)

- Notifications - Branchement et suppression de NotificationContext (698fe31)

- Notifications - Tests de composant + garde-fou (f41cf31)

- Suggestions de taux - Contrat et branchement (36e6b65)

- Prets / Suggestions - Tests de composant + garde-fou (13b0108)

- Apply patch: 0001-RF-301-Patrimoine-Separation-des-deux-moteurs-et-bra.patch via AutoPatcher (50caeb8)

- Analyse - Contrats (4747474)

- Patrimoine - Tests de composant + garde-fou (104a4f9)

- [FIX] RF-302 (ade5774)

- Tresorerie - Contrats (et decision du point ouvert Patrimoine/Tresorerie) (b679d91)

- Mise à jour de l'état d'avancement (f5b5244)

- Trésorerie - Branchement et extraction des fonctions unitaires (f8acd35)

- Trésorerie - Tests de composant + garde-fou (4e982a7)

- Overview - Contrat OverviewInput (8bd1263)

- Overview - Branchement et suppression de la fuite de résultat (fe903ef)

- Overview - Tests de composant + garde-fou (7111b42)

- Analyse - Branchement et suppression de la fuite de résultat (00e7d0b)

- Analyse - Tests de composant + garde-fou (25d8e25)

- Mutations - CommandServices par domaine (ed0940b)

- Persistance palier 1 - Ports de lecture par domaine (d2684b1)

- Persistance palier 1 - Retraite branchee sur les ports de lecture (6602476)

- Persistance palier 1 - Patrimoine branche sur les ports de lecture (546bf03)

- Persistance palier 1 - Tresorerie branchee sur les ports de lecture (276ba67)

- Persistance palier 1 - Fiscalite branchee sur les ports de lecture (b2c24d7)

- Persistance palier 1 - Analyse et Analyse Prets branchees sur les ports de lecture (a1e17af)

- Persistance palier 1 - Overview branche sur les ports de lecture (6a87432)

- Persistance palier 1 - Parametres branche sur les ports de lecture (c527b22)

- Persistance palier 1 - Banque / Import branche sur les ports de lecture (7e765bd)

- Persistance palier 1 - Suggestions de taux / Systeme branches sur les ports de lecture (1e7ce4f)

- OpenAPI - Split par domaine (Retraite) (08ecc36)

- OpenAPI - Split par domaine (Overview) (08bf6b3)

- OpenAPI - Split par domaine (Tresorerie) (37f3fc7)

- OpenAPI - Split par domaine (Patrimoine) (603a02a)

- OpenAPI - Split par domaine (Fiscalite) (eb96465)

- OpenAPI - Split par domaine (Analyse et Analyse Prets) (d281ae6)

- OpenAPI - Split par domaine (Banque / Import) (15a378f)

- OpenAPI - Split par domaine (Objectifs / Notifications) (69f44f6)

- OpenAPI - Split par domaine (Parametres / Systeme) + corrections cross-refs (e98982d)

- Bundle openapi.yaml avant generation (BudgetDataDto/BudgetDataDto1) (7f8a159)

- Mise à jour du plan de refactoring (b942209)

- Socle test-commun (9e6c02d)

- Mode Playwright sans fallback JS + contexte vierge (2f84752)

- Tests de mapping ciblés (Settings, Notifications) (5954468)

- Caractérisation backend des endpoints critiques (93d6e00)

- [VT-400] Renforcement ArchUnit et regles anti-regression (f30ee50)

- FIX VT-100 (7f56a53)

- Patch VT-110 (3d77990)

- Patch VT-120 (64484f6)

- Renforcer `PersistenceAdaptersTest` (8a7d349)

- FIX VT-120b: kind Dépense (enum OpenAPI) dans le dataset BankPointageAnalyseScenarioTest (8deb7fb)

- Test d'echec d'ecriture, memoire non modifiee (0d05357)

- Passage en attente (decision requise sur l'atomicite) (6ce686e)

- Atomicite transactionnelle des facades import/reset/settings + tests de rollback (c13af79)

- SweepEnabled renseigne dans le dataset du test (fichier partage inchange) (cb0429f)

- Scenarios frontend lecture + reload (Overview, Tresorerie, Patrimoine, Parametres, Analyse) (4e17b31)

- Scenario frontend mutation patrimoine -> tresorerie -> overview (9218d13)

- Scenario frontend parametres multi-domaines (e017951)

- Playwright en un seul worker (etat backend partage) (e9edc6b)

- Scenario diagnostique backend indisponible (df48cca)

- Test de persistance après redémarrage Spring (e802dcc)

- Test de concurrence sur mutations critiques (bf2ef0a)

- Verrou de mutation conserve jusqu'a la fin de la transaction (CI #166) (a3fb0a3)

- Suite E2E de référence finale (F1, F3, F4) et nettoyage de functional.spec.js (1f1b8ea)

- Gate de validation des tests avant Maven (15485ad)

- Inventaire des owners et des zones de conflit de la persistance (e8d0980)

- Apply patch: 0001-VT-500b-Pointage-lu-et-ecrit-via-le-backend-GET-poin.patch via AutoPatcher (9578001)

- Round-trip des adapters contre une base H2 reelle (bae2e6f)

- Commands Retraite via port d'ecriture, validation et tests (20203ca)

- Commands Fiscalite via port d'ecriture, validation et tests (f4bc324)

- Comparateur BigDecimal null-safe dans le test round-trip JPA (ad6d4e1)

- Precision NUMERIC(19,8) pour agircPointValue et ratioPointsParEuro (d0ee59f)

- Commands Patrimoine via port d'ecriture, validation et tests (233c660)

- Finaliser les commands Trésorerie (16f2fb7)

- Finaliser les commands Banque (ea28374)

- Commands-Credit-Objectifs-via-ports-d-ecriture (819dbc0)

- Test PostgreSQL + redémarrage Spring (901601a)

- Retirer les dernières mutations génériques (eea20f9)

- Réduire `PersistenceManager` (c39b5f7)

- JPA Objectifs - entites et repositories additifs (da742ed)

- JPA Objectifs - basculer l'adapter (3ef066a)

- JPA Credit - entites et repositories additifs (dbd7541)

- JPA Credit - basculer l'adapter (510cde6)

- JPA Fiscalite - entites et repositories additifs (301044f)

- JPA Fiscalite - basculer l'adapter (029b743)

- JPA Retraite - entites et repositories additifs (61ba739)

- JPA Banque - entites et repositories additifs (80b3891)

- JPA Patrimoine - entites et repositories additifs (fd9e505)

- JPA Tresorerie - entites et repositories additifs (ebba673)

- Passage DB-061 à l'état en cours (2a37774)

- JPA Retraite — basculer l'adapter (cabcbe4)

- JPA Banque — basculer l'adapter (c8aa386)

- Ajout de nouveaux patchs dans le backlog (1088389)

- BankImport : propager les erreurs de persistance (a76e302)

- `updateTaxSettings` — ne plus dépendre implicitement de `sweepEnabled` (dbdadfc)

- NOTIF-010 | Notifications — remplacer `PersistenceManager` par des ports de lecture (9e89a0e)

- Settings — définir l'ownership applicatif par domaine (8be7a6d)

- Results/Mappers — supprimer les dernières fuites fonctionnelles de BudgetDataModel (673917d)

- ArchUnit — interdictions explicites par couche pure (bf441bc)

- Settings — brancher chaque famille sur son owner (b66468f)

- Finaliser Settings sans owner global (24bb78e)

- Settings : supprimer `updateTaxSettings(field,value)` comme fourre-tout (d8a6f79)

- Update du Arch-020 en cours (e831a79)

- Settings : trancher et appliquer la duplication `pass2026/passGrowthRate` (b91877c)

- BudgetDataModel : inventorier puis réduire les usages résiduels (b49307a)

- Snapshot global : isoler import/export/reset (765b0e5)

- HOTFIX (7f55d76)

- ArchUnit : interdictions de dépendances inter-domaines (b414d7c)

- Réconcilier les statuts des backlogs et de la checklist (3d5101a)

- JPA Patrimoine - basculer l'adapter (69cebff)

- JPA Tresorerie - basculer l'adapter (7f3b3a5)

- Round-trip JPA (methode non statique) et regle ArchUnit vide sur fixtures conformes (b4fe6f2)

- Verifier les readers apres bascule JPA (ArchUnit + test d'integration) (237df65)

- Retirer la relation hub Retraite de BudgetDataEntity (3a65eda)

- Retirer la relation hub Fiscalite de BudgetDataEntity (4ae8bc4)

- Retirer la relation hub Objectifs (377d57f)

- Retirer la relation hub Banque (5fe4b15)

- Chantier du découpage en modules maven (51b5227)

- MAVEN-000 | Installer le parent Maven reactor (1b11fe1)

- Extraire `domain-budget` (1448a03)

- HOTFIX (fa9201a)

- Extraire `domain-retirement` (1d40f79)

- Extraire `domain-tax` (c88baf4)

- Extraire `domain-wealth` (5929d72)

- Extraire `domain-bank-pointage` (c7a6e00)

- Extraire `domain-treasury` (cc73b6a)

- Extraire `domain-analysis` (7a5ba77)

- Extraire `domain-credit` et `domain-goals` (4195591)

- Extraire `transition-snapshot` et `application` (commands, factories) (b8b6367)

- Mise à jour des éléments en cours (72a4f9b)

- Extraire `persistence` (db5ddf5)

- `module-info.java` sur les modules purs (hors du chemin critique) (bcebad0)

- Extraire le module `api` (contrat OpenAPI genere) (c26d6a4)

- Deplacer services REST, mappers et modeles de resultat dans `application` (partiel) (d589400)

- MAVEN-103 (lot A): Deplacer la chaine Overview et TresorerieServiceImpl dans `application` (215e41c)

- MAVEN-103 (lot B1): Deplacer le snapshot global et SystemeServiceImpl dans `application` (bc86b85)

- MAVEN 090: Extraire `domain-notifications` (6752e65)

- Notification-input-factory-vers-application (6c53693)

- Reprise des travaux d'architecture. (96c14d4)

- Décisions sur les recommandations (0bf5f11)

- Garde-fou liste fermee BudgetDataModel (0af21c0)

- D3 en attente de reponse (747bf57)

- Réponse fournie pour D3 (53f3219)

- Decisions D1 a D8 tranchees (d40e9a0)

- Principes reviseres et patchs remplaces marques (4d21b2b)

- Garde-fous de graphe Maven (5ee22b1)

- SILO-100 lot A: ports de lecture des parametres par proprietaire (71119cb)

- SILO-100 lot B: SettingsModel recompose cote application depuis les ports proprietaires (4682fc1)

- Retraite sans BudgetDataModel (461b98c)

- Fiscalité sans BudgetDataModel (ImpotsServiceImpl, TaxInputFactory, TaxSimulationPeriodResolver) (50ed8bc)

- Patrimoine sans BudgetDataModel (PatrimoineServiceImpl, PatrimoineInputFactory, PatrimoineMapper) (29e4332)

- Modifier la vue pour avoir le vrai retour d'erreur si la connexion est présente mais qu'une erreur survient (46bffe8)

- FIX CI (fb85503)

- FIX Database corruption (wrong foreign key) (b2b372a)

- Continue to remove useless foreign keys (0ed574e)

- Trésorerie sans BudgetDataModel (0aff984)

- Banque/Pointage sans BudgetDataModel (7d0b68d)

- Fix tests (7a3ad38)

- Analyse sans BudgetDataModel (c75971a)

- Overview sans BudgetDataModel (a869ed0)

- Crédit, Prêts et Suggestions de taux sans BudgetDataModel (6e59b76)

- Objectifs et Notifications sur fragments, garde-fou ArchUnit (5f13ebe)

- SILO-119 (lot A): export et reset du snapshot par fragments (91c21d0)

- Fiscalité sans dépendance à Retraite (TaxablePensionIncome) (9564650)

- Mise à jour des statuts du plan 21 (SILO-110 à SILO-118 terminés) (c4ee3fd)

- SILO-119 (lot B1): ports replace/reset par silo (import et reset par fragments, additif) (254fe65)

- Patrimoine ← Budget : domain-wealth ne référence plus de type de domain-budget (9cfc39e)

- SILO-119 lot B2: import et reset par fragments dans GlobalBudgetSnapshotService, suppression de GlobalBudgetSnapshotWriter (fc5c358)

- BudgetDataModel supprimé d'application et de server (vérification statique, garde-fou ArchUnit, statuts du plan 21) (fca4a98)

- Notifications sans dépendance à Objectifs (ObjectifReachableInput et PlacementBalanceSnapshot propres au silo Notifications) (73d18fb)

- Analyse sans dépendance à Banque/Pointage ni à Budget (types d'entrée propres au silo Analyse) (dd76825)

- Treasury←Retirement, Tax, Wealth : domain-treasury ne référence plus de type des silos Retraite, Fiscalité et Patrimoine (ceec07a)

- Dissoudre domain-budget selon D2 (c24b345)

- FIX CI (d7047ae)

- FIX CI (fc8080e)

- Séparer API et cœur, silo pilote Retraite (1814804)

- FIX CI (9acf947)

- Séparer API et cœur, silo Fiscalité (5e7cf60)

- Séparer API et cœur, silo Patrimoine (e0e2bad)

- Séparer API et cœur, silo Trésorerie (17bec9c)

- Séparer API et cœur, silo Banque/Pointage (d10d893)

- Séparer API et cœur, silo Analyse (aa883a1)

- Séparer API et cœur pour le silo Crédit (765dd7a)

- Séparer API et cœur pour le silo Objectifs (09cd478)

- Séparer API et cœur pour le silo Notifications (c24bc34)

- Séparer API et cœur pour le silo Marché (5438c04)

- Move test file (0342b9b)

- FIX CI (17e8743)

- Application ne dépend plus que des *-api (ad10c83)

- Silo Marché et intégration Enable Banking sortis de server (2a305c5)

- Notifications complètes dans leur silo (dispatch, canaux, paramètres, ports de déduplication et d'abonnements) (6f7f3e3)

- Porte A, services isolés. (df60d47)

- FIX CI (f2ba710)

- Porte A, services isolés, IC bleue et statut terminé. (6fde40c)

- Module infra-jpa (0b1445a)

- Port TransactionRunner et retrait des @Transactional de l'application (db3ed80)

- Persistance Retraite dans son silo (da1282f)

- Persistance Fiscalité dans son silo (39734f4)

- Persistance Objectifs dans son silo (eb74d18)

- Persistance Banque dans son silo (da576f4)

- Persistance Crédit dans son silo (lot A) (0e112be)

- Persistance Patrimoine dans son silo (lot A) (a43e31a)

- Persistance Trésorerie dans son silo (lot A) (905f7eb)

- Persistance Notifications et Marché dans leurs silos (b55c753)

- SILO-206 (71f6d0c)

- Integrite-inter-silos-inventaire (cdd83f8)

- FIX CI (78c02b9)

- Application-api-lot-a (7ff37fc)

- Arbitrage de l'ordre de sortie du cache global (pilote Objectifs, puis généralisation) (6dd974c)

- SILO-240 lot B1: règle de sur-allocation Objectifs → Patrimoine portée dans application (b24b59f)

- SILO-212 lot B1: ecriture directe des objectifs dans goals-core (JpaGoalStore) (f4efb73)

- Silo-212-lot-b2 (f5d5499)

- SILO-300 lot B: cas d'usage Retraite (RetirementUseCase) dans application-api, pilote (935d7be)

- SILO-310 lot A: sauvegarde Retraite par le cas d'usage (RetraiteSaveCommand) (0c72c43)

- SILO-213 lot B (Banque) (537d14d)

- Mise à jour documentaire (2021265)

- Décision (448a902)

- SILO-213 Lot B étape A (68ba717)

- SILO-213 Lot B étape B1 (36ee319)

- SILO-213 Lot B étape B2 (1133ad0)

- SILO-213 Lot B étape B3 (7288025)

- SILO-213 Lot C - Tests (35f4d9e)

- Lot A (paramètres chez leurs propriétaires : Retraite, Fiscalité, Trésorerie) (1684040)

- SILO-220 lot A2 (silo Paramètres) (6c3dd76)

- SILO-220 lot B1: alimentation des tables de paramètres des propriétaires et migration au démarrage (e7dc935)

- Passe le lot B en attente de réponse (décision D9, dépendance circulaire avec SILO-220) (0fa4c88)

- D9 tranchée (option A), lot B de nouveau démarré (19117bd)

- FIX CI et statuer sur certains objectifs (240) (4e2fedc)

- FIX CI et statuer sur certains objectifs (240) (d42b2ff)

- État réel de main (22) et registre des décisions actives (23) (e2a008a)

- Arbitrages du 6 octobre sur DA-03, DA-07 à DA-10, ajout DA-14 et DT-01 (64ce651)

- DA-08 et DA-14 décidées, DA-15 (PASS chez Retraite) proposée (f8b57e6)

- DA-15 décidée, ajout du backlog du reste à faire (24) (449e3d4)

- SILO-214 (lot B) : le silo Crédit écrit directement dans credit_loan (JpaLoanStore) (1d1c114)

- R-10 livré (Crédit lot B), mise à jour de 22 et 24 (e493b44)

- R-72 (Front — vérification d'impact à la suppression d'un placement) (5f375fd)

- R-11 : Credit lot B2 -- tests de concurrence sur le silo Credit (verrou MutationSilo.CREDIT) (5bb19cc)

- Mise à jour du backlog (b4497ec)

- [DO NOT COMPILE] Première version du R-20. Compliqué ... (1d46cb3)

- Patch R50 (05c258d)

- Ajout d'une CI sur les branche autres que main (6da4f28)

- FIX CI ? (3f35cbb)

- Fix compilation failure (b3a7927)

- FIX CI (r-20 lot B1) : signature TresorerieSnapshotWriter, migration cashflow_settings au demarrage, revenus retraite, adaptateur Patrimoine (9e3bf0b)

- R-20 lot B1 (DA-09) : TresorerieCommandService verrouille et transactionne chaque mutation unitaire du silo Tresorerie (meme gabarit que SimulationSettingsCommandService), pour corriger les ecritures concurrentes perdues / ObjectifOptimisticLockingFailureException sur JpaTreasuryStore (16455a5)

- Finalisation R-20 (947a176)

- Mise à jour documentaire (4ec3f05)

- R-01 lot A (24-backlog-reste-a-faire.md) : cablage Liquibase inactif (7fbdef2)

- R-42 (lot B) : le silo Fiscalite (JpaTaxStore) ecrit directement enfants, bareme, surcharges et fiscal_settings (59f8661)

- R-52 : retirer SettingsReader, SettingsModelAssembler et SettingsModel des 12 fichiers d'application (e705ae1)

- Fix CI tests (0baedfe)

- Patch R-30 (03aa3e3)

- R-22 (SILO-216 lot B2) -- Tests de concurrence (verrou du silo Tresorerie) (50f0717)

- Mise à jour du fichier de backlog (21c6f67)

- Patch R-43 (f31fbc9)

- Patch R-31 (34939a1)

- FIX CI (patch 43) (8a1adb8)

- FIX CI (patch 43) (86a3a67)

- R-30 (suite) : retrait du code mort laisse par la bascule vers JpaWealthStore (883d2f2)

- Apply patch: 0033-points-ouverts-24-backlog-reste-a-faire.patch via AutoPatcher (53c8dc6)

- Apply patch: 0001-R-30b-patrimoine-nettoyage.patch via AutoPatcher (ef03eff)

- Apply patch: 0001-R-40-retraite-lot-B-JpaRetirementStore.patch via AutoPatcher (a2c01fd)

- Apply patch: 0002-R-40-correctif-VT-340.patch via AutoPatcher (507283e)

- Apply patch: 0003-R-40-correctif-2-silos-deconnectes.patch via AutoPatcher (2a41479)

- Apply patch: 0004-R-40-correctif-3-ParametersServiceImplTest.patch via AutoPatcher (b44887a)

- Apply patch: 0005-R-40-correctif-4-settingscalculator-npe.patch via AutoPatcher (185be9a)

- Apply patch: 0001-R-41-Retraite-lot-B2-tests-de-concurrence-sur-le-sil.patch via AutoPatcher (b3cfaec)

- Apply patch: R-60-retrait-GlobalCacheLockRelay-mutationLock.patch via AutoPatcher (09188b3)

- Apply patch: R-60-correctif-ParametersServiceImplTest.patch via AutoPatcher (dad9a6e)

- Apply patch: 0001-R-25-cartographie-modules-patchs.patch via AutoPatcher (1e082dc)

- Patch R-01 après suppression de la base (38ad9a2)

- Fix CI (f687e1a)

- Fix CI - 2 (e5797eb)

- Fix CI - 3 (f328179)

- Fic CI - 4 (93c3420)

- Fix CI - 5 (2da708c)

- Apply patch: R-51-retrait-SettingsEntity.patch via AutoPatcher (8101bd8)

- Apply patch: R-51-fix-ci-1.patch via AutoPatcher (5d58d1f)

- Apply patch: 0001-R-25b-cartographie-enrichie.patch via AutoPatcher (e82e052)

- Apply patch: 0001-doc-R-61-decoupage-en-27-sous-patchs.patch via AutoPatcher (7ece458)

- Apply patch: 0001-R-61-01-retirer-BudgetMutatedEvent-et-son-abonne-mor.patch via AutoPatcher (7503452)

- Apply patch: 0002-R-61-02-OverviewMapper-n-utilise-plus-SettingsModel-.patch via AutoPatcher (8bd37a9)

- Apply patch: 0003-R-61-03-TresorerieServiceImpl-bascule-sur-la-vraie-U.patch via AutoPatcher (adb5f9f)

- Apply patch: 0004-doc-R-61-marquer-R-61-01-a-R-61-03-livres-dans-26-se.patch via AutoPatcher (29c8bd7)

- Apply patch: 0005-R-61-04-CacheBackedAppSettings-ne-depend-plus-de-Per.patch via AutoPatcher (c983047)

- Apply patch: 0006-R-61-05-migrer-le-scenario-de-non-orphelinage-vers-g.patch via AutoPatcher (b15fd51)

- Apply patch: R-61-06.patch via AutoPatcher (3386750)

- Apply patch: R-61-07.patch via AutoPatcher (1a36ba8)

- Apply patch: R-61-08-a.patch via AutoPatcher (fce659e)

- Apply patch: R-61-09-a.patch via AutoPatcher (763a8fe)

- Apply patch: R-61-23b-sequencage.patch via AutoPatcher (c06ea80)

- Apply patch: R-61-09-b.patch via AutoPatcher (0c1d1d0)

- Apply patch: R-61-10.patch via AutoPatcher (76f58f6)

- Apply patch: R-61-11.patch via AutoPatcher (4c0e696)

- Apply patch: R-61-12.patch via AutoPatcher (5ff8b1d)

- Apply patch: R-61-13.patch via AutoPatcher (00dec66)

- Apply patch: R-61-14-decoupler-tests-du-hub.patch via AutoPatcher (7bf08f9)

- Apply patch: R-61-15.patch via AutoPatcher (a173e69)

- Apply patch: R-61-16.patch via AutoPatcher (9369674)

- Apply patch: R-61-17.patch via AutoPatcher (5d093a1)

- Apply patch: R-61-18.patch via AutoPatcher (dac442a)

- Apply patch: R-61-19.patch via AutoPatcher (300dab2)

- Apply patch: R-61-20.patch via AutoPatcher (fe22fd2)

- Apply patch: R-61-21.patch via AutoPatcher (cecce21)

- Apply patch: R-61-22.patch via AutoPatcher (81953dc)

- Apply patch: R-61-23.patch via AutoPatcher (5e3e0e2)

- Apply patch: R-61-23b.patch via AutoPatcher (6f0e3df)

- Apply patch: R-61-24.patch via AutoPatcher (75f992e)

- Apply patch: R-61-25.patch via AutoPatcher (2eac32e)

- Apply patch: R-61-26.patch via AutoPatcher (4d97c02)

- Apply patch: R-61-27.patch via AutoPatcher (9d9cbfc)

- Retirer back/persistence et back/transition-snapshot des COPY Docker/cache CI (oubli de R-61-27) (68611f9)

- Apply patch: R-70-silo-table-prefix-archtest.patch via AutoPatcher (6110a0b)

- Apply patch: R-71.patch via AutoPatcher (5eaaf40)

- Apply patch: R-80.patch via AutoPatcher (34d7b00)

- Apply patch: R-81.patch via AutoPatcher (df2797e)

- Apply patch: R-82.patch via AutoPatcher (56e765e)

- Apply patch: R-82-fix-CI.patch via AutoPatcher (1464644)

- Apply patch: R-83.patch via AutoPatcher (2a5300c)

- Apply patch: fix-r83-test-constructors.patch via AutoPatcher (a4a3aa8)

- Apply patch: fix-ci-excel-to-csv-test-import.patch via AutoPatcher (dc2e60d)

- Apply patch: R-84.patch via AutoPatcher (01e7d35)

- Intégration du patch R-85 (ae204b6)

- Intégration du patch R-86 (f6f3a04)

- Intégration du patch R-86 (07419a9)

- Intégration du patch R-87 (1add9a4)

- Intégration du patch R-88 (3e94b61)

- Intégration du patch R-90 (edd9006)

- Intégration du patch R-02 (0b6d2e3)

- Apply patch: R-91.patch via AutoPatcher (08316dd)

- Apply patch: R-91-dockerfile-fix.patch via AutoPatcher (2ae2479)

- Apply patch: r-92-module-info-application-web.patch via AutoPatcher (d81680e)

- Hotfix R-92 : module-info de api via moditect + desactivation du problem matcher Java en CI (a541c6e)

- Fix CI (ed65f26)

- Patch R-93 (d1a49d4)

- Mise à jour des documents de conception (8f42aef)

- Mise en place du plan de séparation de dépôts et correction des fichiers de lancement d'application (fbb1df0)

- Etape 2 de la séparation en dépôts (c1b73e9)

- Etape 3 de la séparation en dépôts (88bfaef)

- Etape 4 de la séparation en dépôts (b549479)

- TEMP Commit en attente de création du dépôt credit (8680842)

- Etape 5 - Extraction silo credit : structure autonome silos/credit, POM domain-credit 0.0.1-SNAPSHOT, BOM et reactor decouple (10d166a)

- Fix CI et publication sur github packages (a819be1)

- Découpler boms et construction d'application (dae0930)

- Extrait de jpa-infra pour faire passer credit dans l'autre dépôt (df6704b)

- Apply patch: 0041-infra-jpa-autonome-sans-parent-interne.patch via AutoPatcher (e0c43eb)

- Supppression du skipTests (5fe0842)

- Non, infra-jpa n'est pas un Runner Springboot (aae12ed)

- Le projet server n'existe plus ... (9f81911)

- Apply patch: 0004-silos-settings-goals-analysis.patch via AutoPatcher (0e94c60)

- Apply patch: 0005-silos-7-domaines-restants.patch via AutoPatcher (e6a5a1c)

- Signalement et correctifs des references obsoletes a back/server (1b334a8)

- Apply patch: MyFamilyBudget-0001-release-workflow.patch via AutoPatcher (25f8023)

- Apply patch: 0001-lot3-myfamilybudget.patch via AutoPatcher (86674ea)

- Ajout d'une section sur le processus de release dans le readme (e10c6cd)

- Ajout de release-orchestrator.yml : resolution/bump du BOM + tag de release, pilote par workflow_dispatch (acd6be7)

- Orchestration release : mise a jour du BOM / version applicative (7b8880a)

- Fix release-orchestrator.yml : utiliser un PAT (ORCHESTRATOR_PAT) au lieu du GITHUB_TOKEN pour que le push redeclenche release.yml/ci-cd.yml (28d3d97)

- Return to SNAPSHOT (24482e5)

- Orchestration release : mise a jour du BOM / version applicative (e284840)

- Modification du release orchestrator pour pousser l'ensemble des poms qui ont changé de version + Return to SNAPSHOT (27e47cc)

- Orchestration release : mise a jour du BOM / version applicative (777637a)


### Corrigé

- Corrige l'URL PUT de updateTresorerieLigne (id manquant dans le path) (336a77d)

- Resoudre credit-api/credit-core depuis GitHub Packages au lieu des sources (889b5d6)

- Copier le pom.xml de myfamilybudget-bom (module reactor manquant) (23ef4d5)

- Fournir aussi le secret maven_settings a l'etape dependency:go-offline (26b8464)


### Divers

- Suppression de silos/ (copie candidate obsolete, silos desormais consommes depuis GitHub Packages) (da949d5)


### Modifié

- Update overview API and service architecture (4b377be)

- Simplify VariableIncomeModel structure (5337392)

- Update placement history point logic (c48cccc)

- Change saveRetraite to return Void (219f895)

- Rename pivotBalanceManual to startBalance (d3aa78d)


### Tests

- Add imports for TresorerieServiceImpl testing (3b21328)

- Update BankTransactionModel constructor in tests (24473e8)


<!-- genere automatiquement par git-cliff, ne pas editer a la main -->
