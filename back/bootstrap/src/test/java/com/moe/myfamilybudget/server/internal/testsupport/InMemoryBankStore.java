package com.moe.myfamilybudget.server.internal.testsupport;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import com.moe.myfamilybudget.domain.bankpointage.model.BankImportModel;
import com.moe.myfamilybudget.domain.bankpointage.model.BankImportMutatedEvent;
import com.moe.myfamilybudget.domain.bankpointage.model.BankTransactionPage;
import com.moe.myfamilybudget.domain.bankpointage.port.BankProvisionStore;
import com.moe.myfamilybudget.domain.bankpointage.port.BankReader;
import com.moe.myfamilybudget.domain.bankpointage.port.BankSnapshotWriter;
import com.moe.myfamilybudget.domain.bankpointage.port.BankTransactionPageReader;
import com.moe.myfamilybudget.domain.bankpointage.port.BankWriter;

/**
 * Silo Banque/Pointage en memoire pour les tests unitaires. Depuis l'etape 3/5 de la migration relationnelle
 * (areas/bank-pointage-relational-migration.md, cote projet), {@code JpaBankStore} reel n'a plus de
 * constructeur simple a adosser a un faux repository (il depend de dix repositories JPA) : ce doublure
 * reimplemente directement {@link BankReader}, {@link BankWriter}, {@link BankSnapshotWriter}, (etape 4/5)
 * {@link BankTransactionPageReader} et (correctif provisions Analyse, 2026-11-29) {@link BankProvisionStore}
 * sur un simple champ {@link BankImportModel} en memoire, sans base ni Spring. Memes regles que le vrai silo
 * (import vide par defaut, jamais {@code null} ; {@code updateBankImport(null)} ignore ; {@code replace}/
 * {@code reset} remplacent sans condition).
 * Les evenements publies sont conserves ({@link #events()}).
 */
public final class InMemoryBankStore implements BankReader, BankWriter, BankSnapshotWriter, BankTransactionPageReader,
        BankProvisionStore {

    private final List<BankImportMutatedEvent> events = new ArrayList<>();
    private final Map<String, Boolean> provisions = new HashMap<>();
    /**
     * CPT-07 (back/doc/architecture/35-backlog-comptes-courants-multiples.md) : equivalent en memoire de
     * la colonne {@code account_id} de {@code bank_transaction} cote reel (depot
     * myfamilybudget-domain-bank-pointage). {@link BankImportModel.BankTransactionModel} ne porte pas ce
     * champ (voir le commentaire de {@code JpaBankStore#rewrite}), d'ou cette table a part, comme pour les
     * provisions ci-dessus.
     */
    private final Map<String, String> transactionAccountIds = new HashMap<>();
    /**
     * CPT-11A/CPT-11B (back/doc/architecture/35-backlog-comptes-courants-multiples.md, section 3.5) :
     * equivalent en memoire de la colonne {@code account_id} de {@code bank_pending_operation} cote reel,
     * meme principe que {@link #transactionAccountIds} cote transactions (CPT-07).
     */
    private final Map<String, String> pendingOperationAccountIds = new HashMap<>();
    private BankImportModel bankImport = emptyImport();

    @Override
    public BankImportModel getBankImport() {
        return bankImport;
    }

    @Override
    public void updateBankImport(BankImportModel bankImport) {
        if (bankImport == null) {
            return;
        }
        this.bankImport = bankImport;
        events.add(new BankImportMutatedEvent("updateBankImport"));
    }

    /**
     * perf-pointage-01 : equivalent en memoire de l'ecriture ciblee de {@code JpaBankStore} (dépôt
     * myfamilybudget-domain-bank-pointage) — ne remplace que le mois {@code monthISO}, les autres mois et le
     * reste de l'import restent inchanges.
     */
    @Override
    public void replaceMatchingForMonth(String monthISO, List<BankImportModel.MatchingLinkModel> links) {
        List<BankImportModel.MatchingModel> matchings = new ArrayList<>(bankImport.matchings().stream()
                .filter(m -> !monthISO.equals(m.month()))
                .toList());
        matchings.add(new BankImportModel.MatchingModel(monthISO, links));
        this.bankImport = new BankImportModel(bankImport.columnMapping(), bankImport.categories(),
                bankImport.rules(), bankImport.transactions(), bankImport.pendingOperations(), matchings);
        events.add(new BankImportMutatedEvent("replaceMatchingForMonth"));
    }

    /**
     * CPT-07 : equivalent en memoire de {@code JpaBankStore#assignAccountToTransactions} — identifiants
     * absents de l'import courant : ignores silencieusement, comme cote reel.
     */
    @Override
    public void assignAccountToTransactions(List<String> transactionIds, String accountId) {
        if (transactionIds == null || transactionIds.isEmpty()) {
            return;
        }
        Set<String> knownIds = bankImport.transactions().stream()
                .map(BankImportModel.BankTransactionModel::id)
                .collect(Collectors.toSet());
        boolean any = false;
        for (String transactionId : transactionIds) {
            if (knownIds.contains(transactionId)) {
                transactionAccountIds.put(transactionId, accountId);
                any = true;
            }
        }
        if (any) {
            events.add(new BankImportMutatedEvent("assignAccountToTransactions"));
        }
    }

    /** Compte rattaché à une transaction (par {@link #assignAccountToTransactions}), {@code null} si aucun. */
    public String accountIdOf(String transactionId) {
        return transactionAccountIds.get(transactionId);
    }

    /**
     * CPT-10 (back/doc/architecture/35-backlog-comptes-courants-multiples.md, section 3.3) : equivalent en
     * memoire de {@code JpaBankStore#findTransactionsByAccount}, pour les tests de deplacement de
     * transaction vers un autre compte.
     */
    @Override
    public List<BankImportModel.BankTransactionModel> findTransactionsByAccount(String accountId) {
        if (accountId == null || accountId.isBlank()) {
            return List.of();
        }
        return bankImport.transactions().stream()
                .filter(t -> accountId.equals(transactionAccountIds.get(t.id())))
                .toList();
    }

    /**
     * CPT-11B : equivalent en memoire de {@code JpaBankStore#assignAccountToPendingOperations} — memes
     * regles que {@link #assignAccountToTransactions} cote transactions (identifiants absents de l'import
     * courant : ignores silencieusement).
     */
    @Override
    public void assignAccountToPendingOperations(List<String> pendingOperationIds, String accountId) {
        if (pendingOperationIds == null || pendingOperationIds.isEmpty()) {
            return;
        }
        Set<String> knownIds = bankImport.pendingOperations().stream()
                .map(BankImportModel.PendingOperationModel::id)
                .collect(Collectors.toSet());
        boolean any = false;
        for (String pendingOperationId : pendingOperationIds) {
            if (knownIds.contains(pendingOperationId)) {
                pendingOperationAccountIds.put(pendingOperationId, accountId);
                any = true;
            }
        }
        if (any) {
            events.add(new BankImportMutatedEvent("assignAccountToPendingOperations"));
        }
    }

    /** Compte rattache a une operation en attente (par {@link #assignAccountToPendingOperations}), {@code null} si aucun. */
    public String pendingOperationAccountIdOf(String pendingOperationId) {
        return pendingOperationAccountIds.get(pendingOperationId);
    }

    /**
     * CPT-11A : equivalent en memoire de {@code JpaBankStore#findPendingOperationsByAccount}.
     */
    @Override
    public List<BankImportModel.PendingOperationModel> findPendingOperationsByAccount(String accountId) {
        if (accountId == null || accountId.isBlank()) {
            return List.of();
        }
        return bankImport.pendingOperations().stream()
                .filter(op -> accountId.equals(pendingOperationAccountIds.get(op.id())))
                .toList();
    }

    @Override
    public void replace(BankImportModel bankImport) {
        this.bankImport = bankImport != null ? bankImport : emptyImport();
        events.add(new BankImportMutatedEvent("replace"));
    }

    @Override
    public void reset() {
        this.bankImport = emptyImport();
        events.add(new BankImportMutatedEvent("reset"));
    }

    /**
     * Colonnes triables, meme whitelist et meme comportement par defaut que
     * {@code JpaBankStore#SORTABLE_COLUMNS} cote reel : une cle non listee ici (dont "categoryId") retombe
     * sur le tri par defaut (date decroissante).
     */
    private static final Map<String, Comparator<BankImportModel.BankTransactionModel>> SORT_COMPARATORS =
            Map.of(
                    "date", Comparator.comparing(BankImportModel.BankTransactionModel::date),
                    "label", Comparator.comparing(tx -> tx.label().toLowerCase(Locale.ROOT)),
                    "amount", Comparator.comparing(BankImportModel.BankTransactionModel::amount));

    /**
     * Etape 4/5 : filtre/trie/pagine la liste en memoire, comme le fait le vrai silo cote SQL. Les 4 filtres
     * de colonne (libelle, date, montant, categorie) et le tri (sortBy/sortDir) sont tous appliques ici
     * avant la pagination, exactement comme la requete JPQL cote {@code JpaBankStore} : un filtre, quelle
     * que soit la colonne visee, ou un tri, ne doit jamais repartir ses resultats sur plusieurs pages
     * distinctes de celles que cette methode retourne elle-meme.
     */
    @Override
    public BankTransactionPage findTransactions(Boolean categorized, String search, String dateFilter,
            String amountFilter, String categoryFilter, String sortBy, String sortDir, int page, int size,
            String accountId) {
        // CPT-04B : accountId volontairement ignoré ici. BankImportModel.BankTransactionModel (le modèle
        // en mémoire que cette doublure manipule) ne porte pas account_id - seule la vraie base (voir
        // JpaBankStoreTest, qui exerce le filtre par compte directement sur BankTransactionEntity) le
        // peut. Ignorer ce paramètre dans la doublure équivaut à ne jamais filtrer par compte, ce qui ne
        // fausse aucun test existant (aucun ne passe accountId).
        String normalizedSearch = (search == null || search.isBlank()) ? null : search.trim().toLowerCase(Locale.ROOT);
        String normalizedDateFilter = (dateFilter == null || dateFilter.isBlank())
                ? null : dateFilter.trim().toLowerCase(Locale.ROOT);
        String normalizedAmountFilter = (amountFilter == null || amountFilter.isBlank())
                ? null : amountFilter.trim().replace(",", ".").replaceAll("[\\s€]", "");
        String normalizedCategoryFilter = (categoryFilter == null || categoryFilter.isBlank())
                ? null : categoryFilter.trim();
        Comparator<BankImportModel.BankTransactionModel> comparator = sortBy == null
                ? null : SORT_COMPARATORS.get(sortBy.trim().toLowerCase(Locale.ROOT));
        Comparator<BankImportModel.BankTransactionModel> effectiveComparator = comparator == null
                ? Comparator.comparing(BankImportModel.BankTransactionModel::date).reversed()
                : ("asc".equalsIgnoreCase(sortDir) ? comparator : comparator.reversed());
        List<BankImportModel.BankTransactionModel> filtered = bankImport.transactions().stream()
                .filter(tx -> categorized == null || categorized == !tx.categoryId().isBlank())
                .filter(tx -> normalizedSearch == null || tx.label().toLowerCase(Locale.ROOT).contains(normalizedSearch))
                .filter(tx -> normalizedDateFilter == null
                        || displayDate(tx.date()).toLowerCase(Locale.ROOT).contains(normalizedDateFilter))
                .filter(tx -> normalizedAmountFilter == null
                        || tx.amount().toPlainString().contains(normalizedAmountFilter))
                .filter(tx -> matchesCategoryFilter(tx, normalizedCategoryFilter))
                .sorted(effectiveComparator)
                .toList();

        int fromIndex = Math.min(page * size, filtered.size());
        int toIndex = Math.min(fromIndex + size, filtered.size());
        int totalPages = size == 0 ? 0 : (int) Math.ceil(filtered.size() / (double) size);

        return new BankTransactionPage(filtered.subList(fromIndex, toIndex), page, size, filtered.size(),
                totalPages);
    }

    /** Reconstruit la date affichee (JJ/MM/AAAA) a partir de la date ISO stockee, comme la vue cote client. */
    private static String displayDate(String isoDate) {
        String[] parts = isoDate.split("-");
        return parts.length == 3 ? parts[2] + "/" + parts[1] + "/" + parts[0] : isoDate;
    }

    /**
     * {@code categoryFilter} reconnait, outre un identifiant de categorie (compare a la transaction elle-meme
     * ou a l'une de ses ventilations), les jetons reserves {@code "__none__"} (aucune categorie, aucune
     * ventilation) et {@code "__split__"} (au moins une ventilation, quelle que soit sa categorie) — meme
     * logique que {@code BankTransactionRepository#search} cote reel.
     */
    private static boolean matchesCategoryFilter(BankImportModel.BankTransactionModel tx, String categoryFilter) {
        if (categoryFilter == null) {
            return true;
        }
        boolean hasSplits = tx.splits() != null && !tx.splits().isEmpty();
        if (categoryFilter.equals("__none__")) {
            return tx.categoryId().isBlank() && !hasSplits;
        }
        if (categoryFilter.equals("__split__")) {
            return hasSplits;
        }
        return categoryFilter.equals(tx.categoryId())
                || (hasSplits && tx.splits().stream()
                        .anyMatch(s -> categoryFilter.equals(s.categoryId())));
    }

    /** Évènements {@link BankImportMutatedEvent} publiés depuis la création du silo, dans l'ordre. */
    public List<BankImportMutatedEvent> events() {
        return List.copyOf(events);
    }

    @Override
    public Set<String> getProvisionedLineIds(String monthISO) {
        if (monthISO == null) {
            return Set.of();
        }
        return provisions.entrySet().stream()
                .filter(e -> e.getKey().startsWith(monthISO + "|") && Boolean.TRUE.equals(e.getValue()))
                .map(e -> e.getKey().substring(monthISO.length() + 1))
                .collect(Collectors.toSet());
    }

    @Override
    public boolean isProvisioned(String monthISO, String budgetLineId) {
        if (monthISO == null || budgetLineId == null) {
            return false;
        }
        return Boolean.TRUE.equals(provisions.get(monthISO + "|" + budgetLineId));
    }

    @Override
    public boolean toggleProvision(String monthISO, String budgetLineId) {
        if (monthISO == null || budgetLineId == null) {
            return false;
        }
        String key = monthISO + "|" + budgetLineId;
        boolean next = !Boolean.TRUE.equals(provisions.get(key));
        provisions.put(key, next);
        return next;
    }

    @Override
    public void setProvision(String monthISO, String budgetLineId, boolean provisioned) {
        if (monthISO == null || budgetLineId == null) {
            return;
        }
        provisions.put(monthISO + "|" + budgetLineId, provisioned);
    }

    @Override
    public List<BankProvisionItem> getAllProvisions() {
        return provisions.entrySet().stream()
                .map(e -> {
                    int sep = e.getKey().indexOf('|');
                    return new BankProvisionItem(e.getKey().substring(0, sep), e.getKey().substring(sep + 1),
                            e.getValue());
                })
                .toList();
    }

    private static BankImportModel emptyImport() {
        return new BankImportModel(List.of(), List.of(), List.of());
    }
}
