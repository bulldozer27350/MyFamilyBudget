package com.moe.myfamilybudget.application.usecase.bankpointage;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * Cas d'usage « Banque et Pointage » exposé par l'application (R-83, même esprit que {@code TreasuryUseCase}
 * (R-82) : import bancaire, opérations en attente, pointage, SILO-314).
 *
 * <p>Contrat applicatif : il ne connaît ni DTO OpenAPI, ni {@code ResponseEntity}, ni type du silo
 * Banque/Pointage ou des silos lus pour composer les réponses Pointage/Opérations en attente. Le module
 * {@code web} (aujourd'hui {@code StatementBankImportServiceImpl}, {@code PendingOperationsServiceImpl},
 * {@code PointageServiceImpl}) convertit vers/depuis le monde HTTP : les corps de requête (DTO OpenAPI ou
 * {@code Object}) sont ramenés à des {@code Map}/listes avant l'appel, la réponse ({@code Map}) est renvoyée
 * telle quelle (contrat REST déjà « objet libre » sur ce périmètre, inchangé par ce patch).
 *
 * <p>Contrairement à {@code TreasuryUseCase}, ce cas d'usage n'introduit aucun modèle applicatif dédié : le silo
 * Banque/Pointage n'exposait déjà, avant ce patch, que des {@code Map<String, Object>} au-delà de la frontière
 * REST (pas de DTO fortement typé comme pour la Trésorerie). Dupliquer ici le modèle interne de
 * {@code BankImportModel} (huit records imbriqués) n'aurait rien ajouté au contrat et aurait beaucoup élargi la
 * surface du patch pour un bénéfice nul. {@code application-api} reste donc sans dépendance vers
 * {@code bank-pointage-api} ni vers aucun autre module du reactor (D3).
 */
public interface BankPointageUseCase {

    // --- Import bancaire (ex ImportBancaireApi) ---

    /** Compose la réponse Import Bancaire : mapping de colonnes, catégories, règles, transactions. */
    Map<String, Object> getBankImport();

    /**
     * Étape 4 de la migration relationnelle de l'import bancaire (doc/architecture/07-domaine-banque-pointage.md) :
     * page de transactions filtrée par état de catégorisation, pour l'écran de catégorisation (évite de
     * charger l'intégralité des transactions importées, contrairement à {@link #getBankImport()}).
     *
     * @param categorized    {@code true} : transactions déjà catégorisées uniquement ; {@code false} : non
     *                       catégorisées uniquement ; {@code null} : toutes, sans filtre.
     * @param page           numéro de page, 0-based.
     * @param size           taille de page (nombre de transactions par page).
     * @param search         filtre texte sur le libellé (recherche insensible à la casse, sous-chaîne),
     *                       appliqué avant la pagination ; {@code null} ou vide : pas de filtre de recherche.
     * @param dateFilter     filtre texte sur la date affichée (format JJ/MM/AAAA, sous-chaîne), appliqué avant
     *                       la pagination comme {@code search} ; {@code null} ou vide : pas de filtre.
     * @param amountFilter   filtre texte sur le montant (sous-chaîne de sa représentation décimale), appliqué
     *                       avant la pagination comme {@code search} ; {@code null} ou vide : pas de filtre.
     * @param categoryFilter filtre sur la catégorie (identifiant de catégorie, ou jeton réservé
     *                       {@code "__none__"}/{@code "__split__"}), appliqué avant la pagination comme
     *                       {@code search} ; {@code null} ou vide : pas de filtre.
     * @param sortBy         colonne de tri ({@code "date"}, {@code "label"} ou {@code "amount"}), appliqué
     *                       avant la pagination ; toute autre valeur (y compris {@code null}, vide, ou une
     *                       colonne non triable comme la catégorie) retombe sur le tri par défaut (date
     *                       décroissante).
     * @param sortDir        sens du tri ({@code "asc"} ou {@code "desc"} ; toute autre valeur, y compris
     *                       {@code null}, équivaut à {@code "desc"}) ; ignoré si {@code sortBy} n'est pas
     *                       reconnu.
     * @return une réponse avec les clés {@code transactions}, {@code page}, {@code size},
     *         {@code totalElements}, {@code totalPages}
     */
    Map<String, Object> findBankTransactions(Boolean categorized, int page, int size, String search,
            String dateFilter, String amountFilter, String categoryFilter, String sortBy, String sortDir,
            String accountId);

    /** Remplace le mapping de colonnes de l'import bancaire. */
    void updateBankImportMapping(Map<String, Object> mapping);

    /** Importe un relevé CSV déjà décodé en texte, avec le mapping de colonnes courant. */
    void importBankCSV(String csvText);

    /**
     * Importe des lignes brutes déjà découpées en colonnes, avec un mapping de colonnes explicite.
     *
     * @param accountId compte cible (CPT-07, back/doc/architecture/35-backlog-comptes-courants-multiples.md) ;
     *                   {@code null} ou vide : aucune validation ni rattachement de compte (comportement
     *                   antérieur à CPT-07, conservé tant que les comptes ne sont pas déclarés ou que
     *                   l'écran de confirmation n'est pas encore passé côté appelant)
     * @throws IllegalArgumentException si les colonnes demandées ne correspondent pas aux lignes fournies,
     *                                   ou si {@code accountId} est fourni mais désigne un compte inconnu
     *                                   ou clos
     */
    Map<String, Object> importBankTransactions(List<List<String>> rawRows, List<String> colRoles,
            Map<String, Object> mapping, String accountId);

    /** Ajoute une transaction unique, catégorisée par les règles courantes si elle n'a ni catégorie ni ventilation. */
    Map<String, Object> forceImportBankTransaction(Map<String, Object> transaction);

    /**
     * Remplace les ventilations d'une transaction.
     *
     * @throws BankLigneNotFoundException si {@code txId} ne désigne aucune transaction connue
     * @throws IllegalArgumentException   si la somme des ventilations ne correspond pas au montant de la
     *                                     transaction
     */
    void updateBankTransactionSplits(String txId, List<Map<String, Object>> splits);

    /**
     * CPT-08 (back/doc/architecture/35-backlog-comptes-courants-multiples.md, section 3.4) :
     * supprime définitivement une transaction bancaire, quel que soit le statut (actif/clos) du
     * compte auquel elle est rattachée. Nettoie, dans le même mouvement, les rapprochements qui la
     * citent (elle disparaît de tous les {@code MatchingLinkModel.txIds()} qui la contenaient) et
     * toute opération en attente qui la référence comme transaction liée ({@code linkedTxId}) —
     * repassée au statut {@code "pending"}, {@code linkedTxId}/{@code clearedDate} réinitialisés,
     * même traitement que {@link #unlinkPendingOperation(String)} — pour ne jamais laisser de
     * référence vers une transaction disparue. Sans effet si {@code txId} est absent ou inconnu.
     */
    void deleteTransaction(String txId);

    /**
     * CPT-09 (back/doc/architecture/35-backlog-comptes-courants-multiples.md, section 3.4) : met à
     * jour le commentaire libre d'une transaction bancaire, quel que soit le statut (actif/clos) du
     * compte auquel elle est rattachée, au même titre que la catégorisation. {@code null} ou vide
     * efface le commentaire existant.
     *
     * @throws BankLigneNotFoundException si {@code txId} ne désigne aucune transaction connue
     */
    void setBankTransactionComment(String txId, String comment);

    /**
     * CPT-10 (back/doc/architecture/35-backlog-comptes-courants-multiples.md, section 3.3) : déplace une
     * sélection de transactions vers un autre compte, actif ou clos (correction, pas un import — aucun
     * blocage serveur sur un compte clos : l'avertissement est porté par l'IHM, qui connaît déjà le statut
     * des comptes affichés). La détection de doublon existante est relancée, scopée au compte de
     * destination : toute transaction candidate dont la date/libellé/montant correspond déjà à une
     * transaction du compte de destination est un conflit, résolu par {@code resolutions} (clé :
     * identifiant de la transaction déplacée ; valeur : {@code "merge"} — la transaction déplacée est
     * supprimée, celle déjà présente dans le compte de destination est conservée, son commentaire complété
     * par celui de la transaction déplacée si son propre commentaire était vide — {@code "abandon"} — rien
     * ne change pour cette transaction — ou {@code "force"} — le déplacement a lieu quand même, les deux
     * lignes coexistent dans le compte de destination).
     *
     * <p>Une transaction en conflit sans résolution fournie (ou avec une valeur non reconnue) n'est pas
     * déplacée et apparaît dans la clé {@code "conflicts"} de la réponse, pour que l'IHM demande un choix
     * puis rejoue l'appel avec {@code resolutions} complété.
     *
     * @param transactionIds  identifiants des transactions à déplacer ; les identifiants absents ou
     *                        inconnus sont ignorés silencieusement
     * @param targetAccountId compte de destination
     * @param resolutions     résolution par transaction en conflit (voir ci-dessus) ; {@code null} ou
     *                        absence d'entrée pour une transaction en conflit : aucune résolution fournie
     * @return map avec les clés {@code "moved"} (identifiants effectivement déplacés ou fusionnés, dans
     *         cet ordre) et {@code "conflicts"} (liste de maps {@code transactionId}/{@code
     *         existingTransaction}, cette dernière au même format que {@link #forceImportBankTransaction})
     * @throws IllegalArgumentException si {@code targetAccountId} est vide ou désigne un compte inconnu
     * @throws IllegalStateException    si la gestion des comptes n'est pas disponible (câblage antérieur à
     *                                   CPT-04, qui n'implémentait pas encore cette fonctionnalité)
     */
    Map<String, Object> moveTransactionsToAccount(List<String> transactionIds, String targetAccountId,
            Map<String, String> resolutions);

    /**
     * Ajoute une ligne (catégorie ou règle).
     *
     * @throws IllegalArgumentException si {@code listKey} ne désigne aucune liste connue
     */
    Map<String, Object> addBankImportLigne(String listKey, Map<String, Object> row);

    /**
     * Met à jour un champ d'une ligne (catégorie ou règle).
     *
     * @throws IllegalArgumentException   si {@code listKey} ne désigne aucune liste connue
     * @throws BankLigneNotFoundException si {@code id} ne désigne aucune ligne connue dans cette liste
     */
    void updateBankImportLigne(String listKey, String id, String field, Object value);

    /**
     * Supprime une ligne (catégorie ou règle) ; sans effet si {@code id} est inconnu dans la liste.
     *
     * @throws IllegalArgumentException si {@code listKey} ne désigne aucune liste connue
     */
    void removeBankImportLigne(String listKey, String id);

    /** Catégorise manuellement une transaction, et mémorise la règle associée si un mot-clé est fourni. */
    void setBankImportTransactionCategory(String txId, String categoryId, String ruleKeyword);

    /** Réapplique les règles de catégorisation courantes à toutes les transactions. */
    void recalculateBankImportRules();

    // --- Opérations en attente (ex OperationsEnCoursApi) ---

    /**
     * Compose la réponse Opérations en cours : opérations en attente, transactions, catégories, règles,
     * charges, revenus, dépenses ponctuelles, paramètres.
     */
    Map<String, Object> getPendingOperations();

    /**
     * Rapproche automatiquement les opérations en attente avec les transactions importées.
     *
     * @return une réponse avec les clés {@code matchCount} et {@code needsReviewCount}
     */
    Map<String, Object> reconcilePendingOperations();

    /** Marque une opération en attente comme ignorée ; sans effet si l'identifiant est absent ou inconnu. */
    void ignorePendingOperation(String operationId);

    /**
     * Remet en circulation une opération en attente précédemment rapprochée (manuellement ou
     * automatiquement) : repasse son statut à {@code "pending"} et efface le lien vers la transaction
     * bancaire ({@code linkedTxId}, {@code clearedDate}), sans effet si l'identifiant est absent ou
     * inconnu. Cet état délié est définitif jusqu'à un nouveau rapprochement : aucun processus ne doit
     * recréer ce lien de lui-même.
     */
    void unlinkPendingOperation(String operationId);

    /**
     * CPT-11C (back/doc/architecture/35-backlog-comptes-courants-multiples.md, section 3.5) :
     * réaffecte une sélection d'opérations en attente vers un autre compte (backend seul, action «
     * Changer de compte cible » appelée depuis la vue Pointage à CPT-11D) ; délègue à
     * {@code BankWriter#assignAccountToPendingOperations} (CPT-11B) via le command service. Contrairement à
     * {@link #moveTransactionsToAccount}, aucune détection de doublon n'est relancée : absente du besoin
     * de réaffectation d'une opération en attente (section 3.5).
     *
     * @param pendingOperationIds identifiants des opérations en attente à réaffecter ; les identifiants
     *                            absents ou inconnus sont ignorés silencieusement
     * @param targetAccountId     compte de destination, actif ou clos
     * @throws IllegalArgumentException si {@code targetAccountId} est vide ou désigne un compte inconnu
     * @throws IllegalStateException    si la gestion des comptes n'est pas disponible (câblage antérieur à
     *                                   CPT-04, qui n'implémentait pas encore cette fonctionnalité)
     */
    void changePendingOperationAccount(List<String> pendingOperationIds, String targetAccountId);

    /** Importe des opérations CB en attente depuis des lignes brutes déjà découpées en colonnes. */
    default Map<String, Object> importPendingCB(List<List<String>> rawRows, List<String> colRoles, String dateFormat, boolean usePurchaseDate) {
        return importPendingCB(rawRows, colRoles, dateFormat, usePurchaseDate, null);
    }

    /**
     * CPT-12C : import CB rattache a un compte. La detection de doublon se limite aux operations en
     * attente de ce compte et les operations creees y sont rattachees.
     *
     * @param accountId compte cible ; {@code null} ou vide : detection globale, aucun rattachement
     * @throws IllegalArgumentException compte inconnu ou clos
     */
    Map<String, Object> importPendingCB(List<List<String>> rawRows, List<String> colRoles, String dateFormat,
            boolean usePurchaseDate, String accountId);

    /** Fusionne une opération bancaire importée avec une opération manuelle existante ; sans effet si
     * {@code manualOpId} est absent. */
    void mergePendingOperation(String manualOpId, Map<String, Object> bankOp);

    /** Force l'ajout d'une opération en attente, catégorisée par les règles courantes si besoin. */
    void forceImportPendingOperation(Map<String, Object> operation);

    /**
     * PROV-18 (voir doc/architecture/29-backlog-import-previsions-operations-en-cours.md) : calcule,
     * pour un mois donné, les charges de Trésorerie éligibles à l'import dans les opérations en cours
     * (délègue à {@code TreasuryImportEligibilityFactory}, PROV-17). Lecture seule : ne crée, ne
     * modifie ni ne supprime aucune opération en cours.
     *
     * @param monthISO mois cible au format {@code YYYY-MM}
     * @return les charges éligibles, dans la même forme que le fragment {@code charges} de
     *         {@link #getPendingOperations()}
     */
    List<Map<String, Object>> getTreasuryImportPreview(String monthISO);

    /**
     * PROV-19 (voir doc/architecture/29-backlog-import-previsions-operations-en-cours.md) : importe,
     * pour un mois donné, les charges de Trésorerie sélectionnées par leur identifiant en créant une
     * opération en cours par charge ({@code origin = "treasury-import"}, {@code budgetLineId} = id de
     * la charge, montant/catégorie copiés depuis la charge à l'instant T, date = 1er jour du mois
     * ciblé ou date du jour si ce mois est le mois courant). Réutilise la même logique d'éligibilité
     * que {@link #getTreasuryImportPreview(String)} (PROV-17) : toute charge non éligible (déjà
     * importée ce mois-ci, non certaine, non due ce mois, ou identifiant inconnu) est renvoyée dans
     * {@code skipped} plutôt qu'importée.
     *
     * @param monthISO  mois cible au format {@code YYYY-MM}
     * @param chargeIds identifiants des charges sélectionnées pour l'import
     * @return une map avec {@code "imported"} (les opérations créées, même forme que le fragment
     *         {@code pendingOperations} de {@link #getPendingOperations()}) et {@code "skipped"}
     *         (les identifiants refusés)
     */
    Map<String, Object> importTreasuryCharges(String monthISO, List<String> chargeIds);

    // --- Pointage (ex PointageApi) ---

    /**
     * Compose la réponse Pointage : transactions, catégories, rapprochements, charges, revenus, placements,
     * paramètres.
     */
    Map<String, Object> getPointage();

    /**
     * Enregistre les rapprochements (transaction ↔ ligne budgétaire) d'un mois.
     *
     * @param matchingLinksBody corps de requête brut (liste, ou objet portant une clé {@code links})
     * @throws IllegalArgumentException si {@code monthISO} est vide
     */
    void savePointageMatching(String monthISO, Object matchingLinksBody);

    /**
     * Bascule ou définit l'état de provision ("mis de côté") d'une ligne budgétaire pour un mois donné.
     *
     * @param monthISO     mois au format {@code YYYY-MM}
     * @param budgetLineId identifiant de la ligne budgétaire
     * @param provisioned  état souhaité ({@code true} ou {@code false}), ou {@code null} pour basculer
     * @return nouvel état de la provision
     */
    boolean setPointageProvision(String monthISO, String budgetLineId, Boolean provisioned);

    // --- Comptes courants (CPT-01 à CPT-04, back/doc/architecture/35-backlog-comptes-courants-multiples.md) ---

    /** Liste les comptes courants (actifs et clos), sous la forme {@code id}/{@code label}/{@code status}. */
    List<Map<String, Object>> getAccounts();

    /** Crée un nouveau compte actif et retourne sa représentation ({@code id}/{@code label}/{@code status}). */
    Map<String, Object> createAccount(String label);

    /**
     * Renomme un compte existant.
     *
     * @throws BankLigneNotFoundException si {@code accountId} ne désigne aucun compte connu
     */
    void renameAccount(String accountId, String label);

    /**
     * Clôture un compte : bloque l'import (manuel et automatique) sans restreindre la
     * catégorisation, la ventilation, la suppression ou le commentaire des transactions déjà
     * présentes (section 3.2 du document 35). Un compte clos peut être rouvert.
     *
     * <p>CPT-22 (section 3.2) : toujours autorisée, y compris sur le dernier compte actif restant ;
     * dans ce cas, un nouveau compte actif est alors créé automatiquement pour qu'il en reste
     * toujours au moins un.
     *
     * @throws BankLigneNotFoundException si {@code accountId} ne désigne aucun compte connu
     */
    void closeAccount(String accountId);

    /**
     * Réouvre un compte clos : réactive l'import (manuel et automatique).
     *
     * @throws BankLigneNotFoundException si {@code accountId} ne désigne aucun compte connu
     */
    void reopenAccount(String accountId);

    /**
     * CPT-20C (back/doc/architecture/35-backlog-comptes-courants-multiples.md, section 3.7) :
     * renseigne en une seule fois les 4 réglages de solde d'un compte (solde initial, date pivot,
     * mode pivot, solde à la date pivot) — remplacement complet, jamais de mise à jour partielle
     * ({@link com.moe.myfamilybudget.domain.bankpointage.port.AccountStore#updateBalanceSettings}).
     * Un argument {@code null} efface le réglage existant. Aucune validation de cohérence entre
     * {@code pivotMode} et les champs qu'il active : laissée à l'écran de saisie (vue Import).
     *
     * @throws BankLigneNotFoundException si {@code accountId} ne désigne aucun compte connu
     */
    void updateAccountBalanceSettings(String accountId, BigDecimal initialBalance, String pivotDate,
            String pivotMode, BigDecimal balanceAtPivotDate);
}