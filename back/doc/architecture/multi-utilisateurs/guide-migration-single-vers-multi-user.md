# Guide de migration manuelle : `SINGLE_USER` → `MULTI_USER`

**Exigences couvertes :** `MIG-001`, `MIG-002`, `MIG-003`
**Document de suivi associé :** [epic-09-import-export.md](epic-09-import-export.md)

> [!IMPORTANT]
> **Aucune conversion automatique** : changer `MYFAMILYBUDGET_DEPLOYMENT_MODE` de `SINGLE_USER` à `MULTI_USER` ne convertit **jamais** automatiquement les données existantes. Le transfert s'effectue explicitement par export JSON puis import validé.

## 1. Sauvegarde préalable obligatoire

Avant toute opération d'export ou d'import :
- **PostgreSQL** : effectuer un dump complet (`pg_dump -Fc ...`) et vérifier que l'archive est lisible.
- **H2 (déploiement local `SINGLE_USER`)** : arrêter l'application ou copier le fichier de base dans un répertoire de sauvegarde sécurisé.
- **Rappel sécurité** : l'export JSON contient des données financières sensibles. Stockez-le dans un emplacement chiffré ou restreint et supprimez-le après validation de la migration.

## 2. Export depuis l'instance `SINGLE_USER`

1. Utiliser `WorkspaceSnapshotTransferService.exportEnvelope("SINGLE_USER")` (ou le futur endpoint d'export versionné).
2. Le fichier généré respecte l'enveloppe versionnée (`schemaVersion: "1.0"`, `exportedAt`, `sourceMode`, `data`).
3. Vérifier que le fichier ne contient :
   - aucun mot de passe, hash Argon2id, jeton de session ou secret SMTP ;
   - aucun `workspace_id` cible figé.

## 3. Préparation de l'instance `MULTI_USER`

1. Configurer les variables d'environnement requises (`MYFAMILYBUDGET_DEPLOYMENT_MODE=MULTI_USER`, PostgreSQL, SMTP).
2. Créer le compte utilisateur et valider son adresse e-mail : un nouveau `Workspace` cible vide est créé automatiquement.
3. S'authentifier dans ce `Workspace` cible (session active exclusive).

## 4. Import confirmé dans le `Workspace` cible

> [!WARNING]
> **Remplacement atomique et risque de perte de données** : l'import remplace **l'intégralité** des données actuellement présentes dans le `Workspace` cible. Toute donnée déjà saisie dans ce Workspace et non sauvegardée sera perdue.

1. Appeler `WorkspaceSnapshotTransferService.importEnvelope(envelope, true)` (ou `importLegacyPayload(legacyBody, true)` pour une sauvegarde brute antérieure à la version `"1.0"`).
   - Sans `confirmReplace = true`, l'opération est immédiatement refusée avec un message d'avertissement explicite.
2. Le service exécute, dans cet ordre :
   1. **Validation fail-fast** de la `schemaVersion` et de toutes les références internes (`WorkspaceSnapshotValidator`). En cas d'erreur, rien n'est écrit en base.
   2. **Réallocation des identifiants locaux** (`WorkspaceSnapshotIdRemapper`) : aucun identifiant du JSON n'est réinjecté comme clé primaire cible ; toutes les relations intra- et inter-silos sont réécrites.
   3. **Remplacement transactionnel** sous `WorkspaceContext` courant (`GlobalBudgetSnapshotService.importSnapshot`). En cas d'échec, rollback complet.

## 5. Vérifications post-migration

- Contrôler les totaux (trésorerie, patrimoine, crédits, objectifs, transactions bancaires et rapprochements).
- Vérifier qu'un autre Workspace de l'instance `MULTI_USER` n'est pas affecté (isolation RLS).
- Supprimer le fichier JSON d'export temporaire une fois la recette validée.
