package com.moe.myfamilybudget.application.usecase;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.moe.myfamilybudget.application.command.BankImportCommandService;
import com.moe.myfamilybudget.application.factory.TreasuryImportEligibilityFactory;
import com.moe.myfamilybudget.application.mapper.PointageMapper;
import com.moe.myfamilybudget.application.mapper.StatementBankImportMapper;
import com.moe.myfamilybudget.application.model.PointageModel;
import com.moe.myfamilybudget.application.settings.SettingsComposer;
import com.moe.myfamilybudget.application.usecase.bankpointage.BankLigneNotFoundException;
import com.moe.myfamilybudget.application.usecase.bankpointage.BankPointageUseCase;
import com.moe.myfamilybudget.domain.bankpointage.calculation.BankImportCalculationService;
import com.moe.myfamilybudget.domain.bankpointage.calculation.PointageCalculationService;
import com.moe.myfamilybudget.domain.bankpointage.model.Account;
import com.moe.myfamilybudget.domain.bankpointage.model.AutoMatchResultModel;
import com.moe.myfamilybudget.domain.bankpointage.model.BankImportModel;
import com.moe.myfamilybudget.domain.bankpointage.model.BankImportSummaryModel;
import com.moe.myfamilybudget.domain.bankpointage.model.PendingImportSummaryModel;
import com.moe.myfamilybudget.domain.bankpointage.model.BankTransactionPage;
import com.moe.myfamilybudget.domain.bankpointage.model.TransactionMoveConflictModel;
import com.moe.myfamilybudget.domain.bankpointage.port.AccountStore;
import com.moe.myfamilybudget.domain.bankpointage.port.BankImportChange;
import com.moe.myfamilybudget.domain.bankpointage.port.BankProvisionStore;
import com.moe.myfamilybudget.domain.bankpointage.port.BankReader;
import com.moe.myfamilybudget.domain.bankpointage.port.BankTransactionPageReader;
import com.moe.myfamilybudget.domain.retirement.port.RetirementSettingsReader;
import com.moe.myfamilybudget.domain.settings.port.EconomicAssumptionsReader;
import com.moe.myfamilybudget.domain.settings.port.SimulationSettingsReader;
import com.moe.myfamilybudget.domain.tax.port.TaxSettingsReader;
import com.moe.myfamilybudget.domain.treasury.model.ChargeModel;
import com.moe.myfamilybudget.domain.treasury.port.BudgetReader;
import com.moe.myfamilybudget.domain.treasury.port.TresorerieSettingsReader;
import com.moe.myfamilybudget.domain.wealth.port.PatrimoineReader;

/**
 * Implémentation du cas d'usage Banque et Pointage (R-83, même esprit que {@code DefaultTreasuryUseCase}
 * (R-82), SILO-314).
 *
 * <p>La logique de composition de la réponse (anciennement répartie entre
 * {@code StatementBankImportServiceImpl}, {@code PendingOperationsServiceImpl} et {@code PointageServiceImpl})
 * vit ici, sans {@code ResponseEntity} ni DTO OpenAPI : elle lit ses fragments via les ports des silos
 * ({@link BankReader}, {@link BudgetReader}, {@link PatrimoineReader}, {@link RetirementSettingsReader},
 * {@link TaxSettingsReader}, {@link TresorerieSettingsReader}, {@link SimulationSettingsReader},
 * {@link EconomicAssumptionsReader}), appelle {@link BankImportCalculationService} /
 * {@link PointageCalculationService}, et traduit les types du silo via {@link StatementBankImportMapper} /
 * {@link PointageMapper} (déjà en {@code Map<String, Object>}, contrat REST inchangé). L'écriture passe par
 * {@link BankImportCommandService} ; l'interprétation du {@code listKey} et du {@code field} se fait ici, à la
 * frontière du cas d'usage, comme auparavant à la frontière REST. Les cas « ligne introuvable » et « liste
 * inconnue », auparavant traduits directement en {@code ResponseEntity} dans le contrôleur, sont désormais
 * signalés par {@link BankLigneNotFoundException} et {@link IllegalArgumentException} respectivement : la
 * documentation de {@link BankImportCommandService#modifyBankImport} garantit qu'une exception levée pendant la
 * modification annule la transaction et est propagée telle quelle à l'appelant.
 *
 * <p>Conversion Excel → CSV ({@code convertExcelToCsv}) non reprise ici : utilitaire de format pur qui ne lit ni
 * n'écrit le silo Banque/Pointage (pas de {@link BankReader} ni de {@link BankImportCommandService} impliqués) ;
 * reste porté par {@code StatementBankImportServiceImpl}.
 */
@Service
public class DefaultBankPointageUseCase implements BankPointageUseCase {

    /** Compte cree par le backfill de CPT-02, repli pour les lignes sans compte connu (CPT-12C). */
    private static final String DEFAULT_ACCOUNT_ID = "compte-principal";

    /**
     * CPT-22 (back/doc/architecture/35-backlog-comptes-courants-multiples.md, section 3.2) : libelle
     * du compte cree automatiquement quand la cloture du dernier compte actif n'en laisserait plus
     * aucun.
     */
    private static final String AUTO_CREATED_ACCOUNT_LABEL = "Nouveau compte courant";

    private final BankReader bankReader;
    private final BankTransactionPageReader bankTransactionPageReader;
    private final BudgetReader budgetReader;
    private final PatrimoineReader patrimoineReader;
    private final RetirementSettingsReader retirementSettingsReader;
    private final TaxSettingsReader taxSettingsReader;
    private final TresorerieSettingsReader tresorerieSettingsReader;
    private final SimulationSettingsReader simulationSettingsReader;
    private final EconomicAssumptionsReader economicAssumptionsReader;
    private final BankImportCommandService bankImportCommandService;
    private final BankImportCalculationService bankImportCalculationService;
    private final PointageCalculationService pointageCalculationService;
    private final StatementBankImportMapper bankImportMapper;
    private final PointageMapper pointageMapper;
    private final BankProvisionStore bankProvisionStore;
    private final AccountStore accountStore;

    public DefaultBankPointageUseCase(
            BankReader bankReader,
            BankTransactionPageReader bankTransactionPageReader,
            BudgetReader budgetReader,
            PatrimoineReader patrimoineReader,
            RetirementSettingsReader retirementSettingsReader,
            TaxSettingsReader taxSettingsReader,
            TresorerieSettingsReader tresorerieSettingsReader,
            SimulationSettingsReader simulationSettingsReader,
            EconomicAssumptionsReader economicAssumptionsReader,
            BankImportCommandService bankImportCommandService,
            BankImportCalculationService bankImportCalculationService,
            PointageCalculationService pointageCalculationService,
            StatementBankImportMapper bankImportMapper,
            PointageMapper pointageMapper) {
        this(bankReader, bankTransactionPageReader, budgetReader, patrimoineReader,
                retirementSettingsReader, taxSettingsReader, tresorerieSettingsReader,
                simulationSettingsReader, economicAssumptionsReader, bankImportCommandService,
                bankImportCalculationService, pointageCalculationService, bankImportMapper,
                pointageMapper, (BankProvisionStore) null, (AccountStore) null);
    }

    public DefaultBankPointageUseCase(
            BankReader bankReader,
            BankTransactionPageReader bankTransactionPageReader,
            BudgetReader budgetReader,
            PatrimoineReader patrimoineReader,
            RetirementSettingsReader retirementSettingsReader,
            TaxSettingsReader taxSettingsReader,
            TresorerieSettingsReader tresorerieSettingsReader,
            SimulationSettingsReader simulationSettingsReader,
            EconomicAssumptionsReader economicAssumptionsReader,
            BankImportCommandService bankImportCommandService,
            BankImportCalculationService bankImportCalculationService,
            PointageCalculationService pointageCalculationService,
            StatementBankImportMapper bankImportMapper,
            PointageMapper pointageMapper,
            BankProvisionStore bankProvisionStore,
            AccountStore accountStore) {
        this.bankReader = bankReader;
        this.bankTransactionPageReader = bankTransactionPageReader;
        this.budgetReader = budgetReader;
        this.patrimoineReader = patrimoineReader;
        this.retirementSettingsReader = retirementSettingsReader;
        this.taxSettingsReader = taxSettingsReader;
        this.tresorerieSettingsReader = tresorerieSettingsReader;
        this.simulationSettingsReader = simulationSettingsReader;
        this.economicAssumptionsReader = economicAssumptionsReader;
        this.bankImportCommandService = bankImportCommandService;
        this.bankImportCalculationService = bankImportCalculationService;
        this.pointageCalculationService = pointageCalculationService;
        this.bankImportMapper = bankImportMapper;
        this.pointageMapper = pointageMapper;
        this.bankProvisionStore = bankProvisionStore;
        this.accountStore = accountStore;
    }

    @Autowired
    public DefaultBankPointageUseCase(
            BankReader bankReader,
            BankTransactionPageReader bankTransactionPageReader,
            BudgetReader budgetReader,
            PatrimoineReader patrimoineReader,
            RetirementSettingsReader retirementSettingsReader,
            TaxSettingsReader taxSettingsReader,
            TresorerieSettingsReader tresorerieSettingsReader,
            SimulationSettingsReader simulationSettingsReader,
            EconomicAssumptionsReader economicAssumptionsReader,
            BankImportCommandService bankImportCommandService,
            BankImportCalculationService bankImportCalculationService,
            PointageCalculationService pointageCalculationService,
            StatementBankImportMapper bankImportMapper,
            PointageMapper pointageMapper,
            Optional<BankProvisionStore> bankProvisionStore,
            AccountStore accountStore) {
        this(bankReader, bankTransactionPageReader, budgetReader, patrimoineReader,
                retirementSettingsReader, taxSettingsReader, tresorerieSettingsReader,
                simulationSettingsReader, economicAssumptionsReader, bankImportCommandService,
                bankImportCalculationService, pointageCalculationService, bankImportMapper,
                pointageMapper, bankProvisionStore != null ? bankProvisionStore.orElse(null) : null,
                accountStore);
    }

    // ---------------------------------------------------------------------------
    // Import bancaire
    // ---------------------------------------------------------------------------

    /**
     * CPT-12A : remplit les correspondances id -> accountId des transactions et des opérations en
     * attente. Sans gestion de comptes ({@code accountStore} absent), elles restent vides.
     */
    private void collectAccountIds(Map<String, String> transactionAccountIds,
            Map<String, String> pendingOperationAccountIds) {
        if (accountStore == null) {
            return;
        }
        for (Account account : accountStore.findAll()) {
            for (BankImportModel.BankTransactionModel tx : bankReader.findTransactionsByAccount(account.id())) {
                transactionAccountIds.put(tx.id(), account.id());
            }
            for (BankImportModel.PendingOperationModel op : bankReader.findPendingOperationsByAccount(account.id())) {
                pendingOperationAccountIds.put(op.id(), account.id());
            }
        }
    }

    /**
     * CPT-12A (back/doc/architecture/35-backlog-comptes-courants-multiples.md, section 5) : enrichit
     * chaque transaction/opération en attente de son {@code accountId} (lecture seule), calculé à partir
     * de {@link AccountStore#findAll()} et de {@link BankReader#findTransactionsByAccount}/
     * {@link BankReader#findPendingOperationsByAccount} (CPT-10/CPT-11A) — {@link BankImportModel} ne
     * porte pas lui-même cette notion. {@code accountStore} absent (constructeur de compatibilité sans
     * gestion de comptes) : comportement antérieur à CPT-12A, inchangé.
     */
    @Override
    public Map<String, Object> getBankImport() {
        BankImportModel current = bankReader.getBankImport();
        Map<String, String> transactionAccountIds = new HashMap<>();
        Map<String, String> pendingOperationAccountIds = new HashMap<>();
        collectAccountIds(transactionAccountIds, pendingOperationAccountIds);
        return bankImportMapper.toBankImportResponseMap(current, transactionAccountIds, pendingOperationAccountIds);
    }

    /**
     * Étape 4 de la migration relationnelle de l'import bancaire : page filtrée et triée, pour la
     * catégorisation. Les 4 filtres de colonne (libellé, date, montant, catégorie) ainsi que le tri
     * (sortBy/sortDir) sont tous appliqués avant la pagination par {@link #bankTransactionPageReader} :
     * aucun n'est refiltré ni retrié ici, après coup, sur la seule page déjà renvoyée.
     */
    @Override
    public Map<String, Object> findBankTransactions(Boolean categorized, int page, int size, String search,
            String dateFilter, String amountFilter, String categoryFilter, String sortBy, String sortDir,
            String accountId) {
        BankTransactionPage result = bankTransactionPageReader.findTransactions(categorized, search, dateFilter,
                amountFilter, categoryFilter, sortBy, sortDir, page, size, accountId);
        Map<String, Object> response = new HashMap<>();
        response.put("transactions", result.transactions().stream()
                .map(bankImportMapper::toTransactionMap)
                .collect(Collectors.toList()));
        response.put("page", result.page());
        response.put("size", result.size());
        response.put("totalElements", result.totalElements());
        response.put("totalPages", result.totalPages());
        return response;
    }

    @Override
    public void updateBankImportMapping(Map<String, Object> mapping) {
        BankImportModel.BankColumnMappingModel newMapping = bankImportMapper.toColumnMappingModel(mapping);
        // SILO-213 (lot B, etape b2) : lecture, modification et ecriture sous le verrou du silo Banque.
        bankImportCommandService.modifyBankImport(current -> BankImportChange.write(new BankImportModel(
                newMapping,
                current.categories(),
                current.rules(),
                current.transactions(),
                current.pendingOperations(),
                current.matchings()
        ), null));
    }

    @Override
    public void importBankCSV(String csvText) {
        final String csv = csvText != null ? csvText : "";

        // SILO-213 (lot B, etape b2) : lecture, calcul et ecriture sous le verrou du silo Banque.
        bankImportCommandService.modifyBankImport(current -> {
            BankImportModel.BankColumnMappingModel mappingModel = current.columnMapping();

            List<String> colRoles = new ArrayList<>();
            if (mappingModel.dateCol() != null) colRoles.add("date");
            if (mappingModel.labelCol() != null) colRoles.add("label");
            if (mappingModel.amountCol() != null) colRoles.add("amount");

            List<List<String>> rawRows = bankImportCalculationService.parseCSVText(csv, mappingModel.delimiter());
            if (mappingModel.hasHeader() && !rawRows.isEmpty()) {
                rawRows = rawRows.subList(1, rawRows.size());
            }

            BankImportSummaryModel summary = bankImportCalculationService.importTransactions(
                    rawRows, colRoles, mappingModel, current.transactions(), current.rules()
            );

            List<BankImportModel.BankTransactionModel> allTransactions = new ArrayList<>(current.transactions());
            allTransactions.addAll(summary.newTransactions());

            return BankImportChange.write(new BankImportModel(
                    summary.updatedMapping(),
                    current.categories(),
                    current.rules(),
                    allTransactions,
                    current.pendingOperations(),
                    current.matchings()
            ), null);
        });
    }

    @Override
    public Map<String, Object> importBankTransactions(
            List<List<String>> rawRows, List<String> colRoles, Map<String, Object> mapping, String accountId) {
        // CPT-07 (back/doc/architecture/35-backlog-comptes-courants-multiples.md) : validation du compte
        // cible avant tout calcul/ecriture. accountStore == null (wiring anterieur a CPT-04, encore utilise
        // par certains tests) ou accountId vide : aucune validation ni rattachement, comportement
        // strictement identique a avant CPT-07.
        boolean assignAccount = accountStore != null && accountId != null && !accountId.isBlank();
        if (assignAccount) {
            Account account = accountStore.findById(accountId)
                    .orElseThrow(() -> new IllegalArgumentException("Compte cible inconnu : " + accountId));
            if (!account.isActif()) {
                throw new IllegalArgumentException(
                        "Le compte \"" + account.label() + "\" est clos : import impossible.");
            }
        }

        // La conversion du mapping demande ne depend pas de l'import courant : elle reste hors verrou.
        BankImportModel.BankColumnMappingModel requestedMapping = mapping != null
                ? bankImportMapper.toColumnMappingModel(mapping)
                : null;

        // CPT-12D (back/doc/architecture/35-backlog-comptes-courants-multiples.md, section 5, lot D) :
        // la detection de doublon est relancee contre les seules transactions deja rattachees au compte
        // cible (meme port que CPT-10, BankReader#findTransactionsByAccount), pas contre tout le silo —
        // sinon une transaction identique importee sur un autre compte etait ignoree a tort comme
        // doublon, faussant le cumul inter-comptes (section 3.7 du document 35). Lu hors du verrou
        // d'ecriture principal, meme raisonnement que le rattachement post-import ci-dessous (CPT-07) et
        // que moveTransactionsToAccount (CPT-10). Aucun compte cible (comportement anterieur a CPT-07) :
        // comportement inchange, dedoublonnage global sur les transactions courantes.
        List<BankImportModel.BankTransactionModel> existingForDedup = assignAccount
                ? bankReader.findTransactionsByAccount(accountId)
                : null;

        // SILO-213 (lot B, etape b2) : lecture, calcul et ecriture sous le verrou du silo Banque. Une
        // IllegalArgumentException du calcul (colonnes/lignes incoherentes) annule la transaction et est
        // propagee telle quelle (cf. javadoc de BankImportCommandService#modifyBankImport) ; le contrôleur la
        // traduit en 400.
        BankImportSummaryModel summary = bankImportCommandService.<BankImportSummaryModel>modifyBankImport(current -> {
            BankImportModel.BankColumnMappingModel mappingModel =
                    requestedMapping != null ? requestedMapping : current.columnMapping();

            List<BankImportModel.BankTransactionModel> dedupScope = existingForDedup != null
                    ? existingForDedup
                    : (current.transactions() != null ? current.transactions() : Collections.emptyList());

            BankImportSummaryModel result = bankImportCalculationService.importTransactions(
                    rawRows,
                    colRoles,
                    mappingModel,
                    dedupScope,
                    current.rules()
            );

            List<BankImportModel.BankTransactionModel> allTransactions = new ArrayList<>(
                    current.transactions() != null ? current.transactions() : Collections.emptyList()
            );
            allTransactions.addAll(result.newTransactions());

            return BankImportChange.write(new BankImportModel(
                    result.updatedMapping(),
                    current.categories(),
                    current.rules(),
                    allTransactions,
                    current.pendingOperations(),
                    current.matchings()
            ), result);
        });

        // CPT-07 : rattachement des transactions nouvellement creees au compte cible, hors du verrou
        // d'ecriture principal (meme raisonnement que DefaultEnableBankingSyncService cote bank-pointage) —
        // BankImportModel ne porte pas lui-meme de notion de compte.
        if (assignAccount && !summary.newTransactions().isEmpty()) {
            bankImportCommandService.assignAccountToTransactions(
                    summary.newTransactions().stream().map(BankImportModel.BankTransactionModel::id).toList(),
                    accountId);
        }

        return bankImportMapper.toImportSummaryMap(summary);
    }

    @Override
    public Map<String, Object> forceImportBankTransaction(Map<String, Object> transaction) {
        BankImportModel.BankTransactionModel tx = bankImportMapper.toTransactionModel(transaction);

        // SILO-213 (lot B, etape b2) : lecture, calcul et ecriture sous le verrou du silo Banque.
        BankImportModel.BankTransactionModel finalTx = bankImportCommandService.modifyBankImport(current -> {
            List<BankImportModel.BankImportRuleModel> rules = current.rules() != null ? current.rules() : Collections.emptyList();

            List<BankImportModel.BankTransactionModel> categorized = bankImportCalculationService.applyRulesToTransactions(List.of(tx), rules);
            BankImportModel.BankTransactionModel resolvedTx = (!categorized.isEmpty()) ? categorized.get(0) : tx;

            List<BankImportModel.BankTransactionModel> updatedTxs = new ArrayList<>(
                    current.transactions() != null ? current.transactions() : Collections.emptyList()
            );
            updatedTxs.add(resolvedTx);

            return BankImportChange.write(new BankImportModel(
                    current.columnMapping(),
                    current.categories(),
                    current.rules(),
                    updatedTxs,
                    current.pendingOperations(),
                    current.matchings()
            ), resolvedTx);
        });

        return bankImportMapper.toTransactionMap(finalTx);
    }

    @Override
    public void updateBankTransactionSplits(String txId, List<Map<String, Object>> splits) {
        List<BankImportModel.BankTransactionSplitModel> splitModels = bankImportMapper.toSplitModelList(splits);

        // SILO-213 (lot B, etape b2) : lecture, controle et ecriture sous le verrou du silo Banque.
        bankImportCommandService.modifyBankImport(current -> {
            List<BankImportModel.BankTransactionModel> currentTxs = current.transactions();

            int txIndex = -1;
            for (int i = 0; i < currentTxs.size(); i++) {
                if (currentTxs.get(i).id().equals(txId)) {
                    txIndex = i;
                    break;
                }
            }
            if (txIndex == -1) {
                throw new BankLigneNotFoundException("Transaction bancaire introuvable : " + txId);
            }

            BankImportModel.BankTransactionModel existingTx = currentTxs.get(txIndex);
            BankImportModel.BankTransactionModel updatedTx = new BankImportModel.BankTransactionModel(
                    existingTx.id(),
                    existingTx.date(),
                    existingTx.label(),
                    existingTx.type(),
                    existingTx.amount(),
                    existingTx.categoryId(),
                    splitModels
            );

            // IllegalArgumentException propagee telle quelle si la somme des ventilations ne correspond pas
            // au montant de la transaction (cf. javadoc de la classe) ; le contrôleur la traduit en 400.
            updatedTx.validateSplits();

            List<BankImportModel.BankTransactionModel> updatedTxs = new ArrayList<>(currentTxs);
            updatedTxs.set(txIndex, updatedTx);

            return BankImportChange.write(new BankImportModel(
                    current.columnMapping(),
                    current.categories(),
                    current.rules(),
                    updatedTxs,
                    current.pendingOperations(),
                    current.matchings()
            ), null);
        });
    }

    /**
     * CPT-08 (back/doc/architecture/35-backlog-comptes-courants-multiples.md, section 3.4) : sans
     * ajout de port dédié côté {@code bank-pointage} — contrairement à {@code assignAccountToTransactions}
     * (CPT-07), la suppression d'une transaction se représente nativement dans {@link BankImportModel}
     * (il suffit de la retirer de {@code transactions()}), et {@code JpaBankStore#rewrite} préserve déjà
     * {@code account_id} à travers une réécriture complète (CPT-02/CPT-04B). Passe donc par
     * {@link #bankImportCommandService} comme {@link #unlinkPendingOperation(String)}, sans toucher au
     * silo {@code bank-pointage-core}.
     */
    @Override
    public void deleteTransaction(String txId) {
        if (txId == null || txId.isBlank()) {
            return;
        }
        bankImportCommandService.modifyBankImport(current -> {
            List<BankImportModel.BankTransactionModel> updatedTxs = current.transactions().stream()
                    .filter(tx -> !tx.id().equals(txId))
                    .collect(Collectors.toList());
            if (updatedTxs.size() == current.transactions().size()) {
                // Identifiant absent ou déjà supprimé : aucun effet (même convention que
                // ignorePendingOperation/unlinkPendingOperation sur un identifiant inconnu).
                return BankImportChange.unchanged(null);
            }

            List<BankImportModel.PendingOperationModel> updatedOps = current.pendingOperations().stream()
                    .map(op -> txId.equals(op.linkedTxId())
                            ? new BankImportModel.PendingOperationModel(
                            op.id(), op.date(), op.expectedDate(), op.type(), op.refNumber(),
                            op.label(), op.amount(), op.categoryId(), "pending", null,
                            null, op.notes(), op.splits(), op.budgetLineId(), op.origin())
                            : op)
                    .collect(Collectors.toList());

            List<BankImportModel.MatchingModel> updatedMatchings = current.matchings().stream()
                    .map(matching -> new BankImportModel.MatchingModel(
                            matching.month(),
                            matching.links().stream()
                                    .map(link -> !link.txIds().contains(txId)
                                            ? link
                                            : new BankImportModel.MatchingLinkModel(
                                                    link.budgetLineId(),
                                                    link.txIds().stream()
                                                            .filter(id -> !id.equals(txId))
                                                            .collect(Collectors.toList())))
                                    .collect(Collectors.toList())))
                    .collect(Collectors.toList());

            return BankImportChange.write(new BankImportModel(
                    current.columnMapping(), current.categories(), current.rules(),
                    updatedTxs, updatedOps, updatedMatchings
            ), null);
        });
    }

    /**
     * CPT-09 (back/doc/architecture/35-backlog-comptes-courants-multiples.md, section 3.4) : même
     * schéma que {@link #updateBankTransactionSplits}, le commentaire faisant lui aussi partie de
     * {@link BankImportModel.BankTransactionModel}.
     */
    @Override
    public void setBankTransactionComment(String txId, String comment) {
        String normalizedComment = comment != null ? comment : "";

        // SILO-213 (lot B, etape b2) : lecture, controle et ecriture sous le verrou du silo Banque.
        bankImportCommandService.modifyBankImport(current -> {
            List<BankImportModel.BankTransactionModel> currentTxs = current.transactions();

            int txIndex = -1;
            for (int i = 0; i < currentTxs.size(); i++) {
                if (currentTxs.get(i).id().equals(txId)) {
                    txIndex = i;
                    break;
                }
            }
            if (txIndex == -1) {
                throw new BankLigneNotFoundException("Transaction bancaire introuvable : " + txId);
            }

            BankImportModel.BankTransactionModel existingTx = currentTxs.get(txIndex);
            BankImportModel.BankTransactionModel updatedTx = new BankImportModel.BankTransactionModel(
                    existingTx.id(),
                    existingTx.date(),
                    existingTx.label(),
                    existingTx.type(),
                    existingTx.amount(),
                    existingTx.categoryId(),
                    existingTx.splits(),
                    normalizedComment
            );

            List<BankImportModel.BankTransactionModel> updatedTxs = new ArrayList<>(currentTxs);
            updatedTxs.set(txIndex, updatedTx);

            return BankImportChange.write(new BankImportModel(
                    current.columnMapping(),
                    current.categories(),
                    current.rules(),
                    updatedTxs,
                    current.pendingOperations(),
                    current.matchings()
            ), null);
        });
    }

    /**
     * CPT-10 (back/doc/architecture/35-backlog-comptes-courants-multiples.md, section 3.3) : voir la
     * javadoc de {@link BankPointageUseCase#moveTransactionsToAccount}.
     *
     * <p>Lit l'import courant et les transactions déjà présentes dans le compte de destination
     * ({@link BankReader#findTransactionsByAccount}) hors du verrou d'écriture principal — même
     * raisonnement que {@link #importBankTransactions} (CPT-07) : {@link BankImportModel} ne porte pas
     * lui-même de notion de compte. Les transactions sans conflit (ou résolues en {@code force}) sont
     * rattachées au compte cible via {@link BankImportCommandService#assignAccountToTransactions}
     * (écriture ciblée) ; celles résolues en {@code merge} sont supprimées dans un unique passage
     * {@link BankImportCommandService#modifyBankImport}, avec la même logique de nettoyage des
     * rapprochements et opérations en attente liées que {@link #deleteTransaction}, en y ajoutant le
     * report du commentaire de la transaction déplacée sur celle conservée si cette dernière n'en avait
     * pas.
     */
    @Override
    public Map<String, Object> moveTransactionsToAccount(List<String> transactionIds, String targetAccountId,
            Map<String, String> resolutions) {
        if (transactionIds == null || transactionIds.isEmpty()
                || targetAccountId == null || targetAccountId.isBlank()) {
            return toMoveResultMap(Collections.emptyList(), Collections.emptyList());
        }
        if (accountStore == null) {
            throw new IllegalStateException("Gestion des comptes non disponible");
        }
        accountStore.findById(targetAccountId)
                .orElseThrow(() -> new IllegalArgumentException("Compte cible inconnu : " + targetAccountId));

        Map<String, String> safeResolutions = resolutions != null ? resolutions : Collections.emptyMap();

        BankImportModel current = bankReader.getBankImport();
        Map<String, BankImportModel.BankTransactionModel> byId = current.transactions().stream()
                .collect(Collectors.toMap(BankImportModel.BankTransactionModel::id, tx -> tx, (a, b) -> a));
        List<BankImportModel.BankTransactionModel> candidates = transactionIds.stream()
                .map(byId::get)
                .filter(Objects::nonNull)
                .toList();
        if (candidates.isEmpty()) {
            return toMoveResultMap(Collections.emptyList(), Collections.emptyList());
        }

        List<BankImportModel.BankTransactionModel> targetTransactions =
                bankReader.findTransactionsByAccount(targetAccountId);
        Map<String, TransactionMoveConflictModel> conflictByMovedId =
                bankImportCalculationService.findMoveConflicts(candidates, targetTransactions).stream()
                        .collect(Collectors.toMap(TransactionMoveConflictModel::movedTransactionId, c -> c));

        List<TransactionMoveConflictModel> reportedConflicts = new ArrayList<>();
        List<String> toAssign = new ArrayList<>();
        // Déplacée (clé) -> conservée (valeur), pour les conflits résolus en "merge".
        Map<String, BankImportModel.BankTransactionModel> toMerge = new LinkedHashMap<>();

        for (BankImportModel.BankTransactionModel candidate : candidates) {
            TransactionMoveConflictModel conflict = conflictByMovedId.get(candidate.id());
            if (conflict == null) {
                toAssign.add(candidate.id());
                continue;
            }
            String resolution = safeResolutions.get(candidate.id());
            if (resolution == null) {
                reportedConflicts.add(conflict);
                continue;
            }
            switch (resolution.trim().toLowerCase(Locale.ROOT)) {
                case "force" -> toAssign.add(candidate.id());
                case "merge" -> toMerge.put(candidate.id(), conflict.existingInTarget());
                case "abandon" -> { /* Rien ne change pour cette transaction. */ }
                default -> reportedConflicts.add(conflict);
            }
        }

        List<String> moved = new ArrayList<>();
        if (!toAssign.isEmpty()) {
            bankImportCommandService.assignAccountToTransactions(toAssign, targetAccountId);
            moved.addAll(toAssign);
        }
        if (!toMerge.isEmpty()) {
            mergeMovedTransactions(toMerge);
            moved.addAll(toMerge.keySet());
        }

        return toMoveResultMap(moved, reportedConflicts);
    }

    /**
     * CPT-10 : supprime les transactions déplacées résolues en "merge" (clés de {@code toMerge}), en
     * reportant leur commentaire sur la transaction conservée ({@code toMerge.get(movedId).id()}) si
     * celle-ci n'en avait pas — même nettoyage des opérations en attente liées et des rapprochements
     * qu'une suppression ordinaire ({@link #deleteTransaction}).
     */
    private void mergeMovedTransactions(Map<String, BankImportModel.BankTransactionModel> toMerge) {
        bankImportCommandService.modifyBankImport(current -> {
            Map<String, String> keptIdByMovedId = toMerge.entrySet().stream()
                    .collect(Collectors.toMap(Map.Entry::getKey, e -> e.getValue().id()));

            // Décision prise sur l'état courant (sous verrou), pas sur l'état lu avant la détection de
            // conflit : évite de reporter un commentaire devenu obsolète entre-temps.
            Map<String, String> commentToReportByKeptId = new HashMap<>();
            for (String keptId : new java.util.LinkedHashSet<>(keptIdByMovedId.values())) {
                BankImportModel.BankTransactionModel keptFresh = byId(current, keptId);
                if (keptFresh == null || (keptFresh.comment() != null && !keptFresh.comment().isBlank())) {
                    continue;
                }
                keptIdByMovedId.entrySet().stream()
                        .filter(e -> e.getValue().equals(keptId))
                        .map(Map.Entry::getKey)
                        .map(movedId -> byId(current, movedId))
                        .filter(Objects::nonNull)
                        .map(BankImportModel.BankTransactionModel::comment)
                        .filter(c -> c != null && !c.isBlank())
                        .findFirst()
                        .ifPresent(c -> commentToReportByKeptId.put(keptId, c));
            }

            List<BankImportModel.BankTransactionModel> updatedTxs = current.transactions().stream()
                    .filter(tx -> !keptIdByMovedId.containsKey(tx.id()))
                    .map(tx -> {
                        String commentToReport = commentToReportByKeptId.get(tx.id());
                        if (commentToReport == null || commentToReport.isBlank()) {
                            return tx;
                        }
                        return new BankImportModel.BankTransactionModel(tx.id(), tx.date(), tx.label(), tx.type(),
                                tx.amount(), tx.categoryId(), tx.splits(), commentToReport);
                    })
                    .collect(Collectors.toList());

            java.util.Set<String> movedIds = keptIdByMovedId.keySet();
            List<BankImportModel.PendingOperationModel> updatedOps = current.pendingOperations().stream()
                    .map(op -> movedIds.contains(op.linkedTxId())
                            ? new BankImportModel.PendingOperationModel(
                            op.id(), op.date(), op.expectedDate(), op.type(), op.refNumber(),
                            op.label(), op.amount(), op.categoryId(), "pending", null,
                            null, op.notes(), op.splits(), op.budgetLineId(), op.origin())
                            : op)
                    .collect(Collectors.toList());

            List<BankImportModel.MatchingModel> updatedMatchings = current.matchings().stream()
                    .map(matching -> new BankImportModel.MatchingModel(
                            matching.month(),
                            matching.links().stream()
                                    .map(link -> link.txIds().stream().noneMatch(movedIds::contains)
                                            ? link
                                            : new BankImportModel.MatchingLinkModel(
                                                    link.budgetLineId(),
                                                    link.txIds().stream()
                                                            .filter(id -> !movedIds.contains(id))
                                                            .collect(Collectors.toList())))
                                    .collect(Collectors.toList())))
                    .collect(Collectors.toList());

            return BankImportChange.write(new BankImportModel(
                    current.columnMapping(), current.categories(), current.rules(),
                    updatedTxs, updatedOps, updatedMatchings
            ), null);
        });
    }

    private static BankImportModel.BankTransactionModel byId(BankImportModel model, String txId) {
        return model.transactions().stream().filter(t -> t.id().equals(txId)).findFirst().orElse(null);
    }

    private Map<String, Object> toMoveResultMap(List<String> moved, List<TransactionMoveConflictModel> conflicts) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("moved", moved);
        result.put("conflicts", conflicts.stream().map(c -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("transactionId", c.movedTransactionId());
            m.put("existingTransaction", bankImportMapper.toTransactionMap(c.existingInTarget()));
            return m;
        }).collect(Collectors.toList()));
        return result;
    }

    @Override
    public Map<String, Object> addBankImportLigne(String listKey, Map<String, Object> row) {
        if ("categories".equals(listKey)) {
            BankImportModel.CategoryModel newCat = bankImportMapper.toCategoryModel(row);
            // SILO-213 (lot B, etape b2) : lecture, modification et ecriture sous le verrou du silo Banque.
            BankImportModel.CategoryModel created = bankImportCommandService.modifyBankImport(current -> {
                List<BankImportModel.CategoryModel> cats = new ArrayList<>(current.categories());
                cats.add(newCat);
                return BankImportChange.write(new BankImportModel(
                        current.columnMapping(), cats, current.rules(),
                        current.transactions(), current.pendingOperations(), current.matchings()),
                        newCat);
            });
            return bankImportMapper.toCategoryMap(created);
        } else if ("rules".equals(listKey)) {
            BankImportModel.BankImportRuleModel newRule = bankImportMapper.toRuleModel(row);
            BankImportModel.BankImportRuleModel created = bankImportCommandService.modifyBankImport(current -> {
                List<BankImportModel.BankImportRuleModel> rules = new ArrayList<>(current.rules());
                rules.add(newRule);
                return BankImportChange.write(new BankImportModel(
                        current.columnMapping(), current.categories(), rules,
                        current.transactions(), current.pendingOperations(), current.matchings()),
                        newRule);
            });
            return bankImportMapper.toRuleMap(created);
        }
        throw new IllegalArgumentException("Liste inconnue pour l'ajout d'une ligne d'import bancaire : " + listKey);
    }

    @Override
    public void updateBankImportLigne(String listKey, String id, String field, Object value) {
        if ("categories".equals(listKey)) {
            // SILO-213 (lot B, etape b2) : lecture, modification et ecriture sous le verrou du silo Banque.
            bankImportCommandService.modifyBankImport(current -> {
                List<BankImportModel.CategoryModel> cats = current.categories();
                int idx = -1;
                for (int i = 0; i < cats.size(); i++) {
                    if (cats.get(i).id().equals(id)) { idx = i; break; }
                }
                if (idx == -1) {
                    throw new BankLigneNotFoundException("Catégorie introuvable : " + id);
                }

                BankImportModel.CategoryModel existing = cats.get(idx);
                String label = "label".equals(field) ? String.valueOf(value) : existing.label();
                String kind = "kind".equals(field) ? String.valueOf(value) : existing.kind();
                String compressible = "compressible".equals(field) ? String.valueOf(value) : existing.compressible();

                List<BankImportModel.CategoryModel> updated = new ArrayList<>(cats);
                updated.set(idx, new BankImportModel.CategoryModel(existing.id(), label, kind, compressible));
                return BankImportChange.write(new BankImportModel(
                        current.columnMapping(), updated, current.rules(),
                        current.transactions(), current.pendingOperations(), current.matchings()),
                        null);
            });
        } else if ("rules".equals(listKey)) {
            bankImportCommandService.modifyBankImport(current -> {
                List<BankImportModel.BankImportRuleModel> rules = current.rules();
                int idx = -1;
                for (int i = 0; i < rules.size(); i++) {
                    if (rules.get(i).id().equals(id)) { idx = i; break; }
                }
                if (idx == -1) {
                    throw new BankLigneNotFoundException("Règle introuvable : " + id);
                }

                BankImportModel.BankImportRuleModel existing = rules.get(idx);
                String matchText = "matchText".equals(field) ? String.valueOf(value) : existing.matchText();
                String categoryId = "categoryId".equals(field) ? String.valueOf(value) : existing.categoryId();

                List<BankImportModel.BankImportRuleModel> updated = new ArrayList<>(rules);
                updated.set(idx, new BankImportModel.BankImportRuleModel(existing.id(), matchText, categoryId));
                return BankImportChange.write(new BankImportModel(
                        current.columnMapping(), current.categories(), updated,
                        current.transactions(), current.pendingOperations(), current.matchings()),
                        null);
            });
        } else {
            throw new IllegalArgumentException("Liste inconnue pour la mise à jour d'une ligne d'import bancaire : " + listKey);
        }
    }

    @Override
    public void removeBankImportLigne(String listKey, String id) {
        if ("categories".equals(listKey)) {
            // SILO-213 (lot B, etape b2) : lecture, modification et ecriture sous le verrou du silo Banque.
            bankImportCommandService.modifyBankImport(current -> {
                List<BankImportModel.CategoryModel> cats = current.categories().stream()
                        .filter(c -> !c.id().equals(id))
                        .collect(Collectors.toList());
                return BankImportChange.write(new BankImportModel(
                        current.columnMapping(), cats, current.rules(),
                        current.transactions(), current.pendingOperations(), current.matchings()),
                        null);
            });
        } else if ("rules".equals(listKey)) {
            bankImportCommandService.modifyBankImport(current -> {
                List<BankImportModel.BankImportRuleModel> rules = current.rules().stream()
                        .filter(r -> !r.id().equals(id))
                        .collect(Collectors.toList());
                return BankImportChange.write(new BankImportModel(
                        current.columnMapping(), current.categories(), rules,
                        current.transactions(), current.pendingOperations(), current.matchings()),
                        null);
            });
        } else {
            throw new IllegalArgumentException("Liste inconnue pour la suppression d'une ligne d'import bancaire : " + listKey);
        }
    }

    @Override
    public void setBankImportTransactionCategory(String txId, String categoryId, String ruleKeyword) {
        // SILO-213 (lot B, etape b2) : lecture, calcul et ecriture sous le verrou du silo Banque.
        bankImportCommandService.modifyBankImport(current -> {
            List<BankImportModel.BankImportRuleModel> currentRules = current.rules() != null ? current.rules() : Collections.emptyList();
            List<BankImportModel.BankImportRuleModel> newRules = new ArrayList<>(currentRules);

            if (ruleKeyword != null && !ruleKeyword.trim().isEmpty()) {
                String key = ruleKeyword.trim().toUpperCase();
                boolean found = false;
                for (int i = 0; i < newRules.size(); i++) {
                    BankImportModel.BankImportRuleModel r = newRules.get(i);
                    if (r.matchText() != null && r.matchText().trim().toUpperCase().equals(key)) {
                        newRules.set(i, new BankImportModel.BankImportRuleModel(r.id(), r.matchText(), categoryId));
                        found = true;
                        break;
                    }
                }
                if (!found) {
                    newRules.add(new BankImportModel.BankImportRuleModel(null, ruleKeyword.trim(), categoryId));
                }
            }

            List<BankImportModel.BankTransactionModel> currentTxs = current.transactions() != null ? current.transactions() : Collections.emptyList();
            List<BankImportModel.BankTransactionModel> updatedTxs = new ArrayList<>();
            for (BankImportModel.BankTransactionModel t : currentTxs) {
                if (t.id() != null && t.id().equals(txId)) {
                    updatedTxs.add(new BankImportModel.BankTransactionModel(
                            t.id(), t.date(), t.label(), t.type(), t.amount(), categoryId, t.splits()
                    ));
                } else {
                    updatedTxs.add(t);
                }
            }

            List<BankImportModel.BankTransactionModel> finalTxs = bankImportCalculationService.applyRulesToTransactions(updatedTxs, newRules);

            return BankImportChange.write(new BankImportModel(
                    current.columnMapping(),
                    current.categories(),
                    newRules,
                    finalTxs,
                    current.pendingOperations(),
                    current.matchings()
            ), null);
        });
    }

    @Override
    public void recalculateBankImportRules() {
        // SILO-213 (lot B, etape b2) : lecture, calcul et ecriture sous le verrou du silo Banque.
        bankImportCommandService.modifyBankImport(current -> {
            List<BankImportModel.BankTransactionModel> currentTxs = current.transactions() != null ? current.transactions() : Collections.emptyList();
            List<BankImportModel.BankImportRuleModel> currentRules = current.rules() != null ? current.rules() : Collections.emptyList();

            List<BankImportModel.BankTransactionModel> recalculated = bankImportCalculationService.applyRulesToTransactions(currentTxs, currentRules);

            return BankImportChange.write(new BankImportModel(
                    current.columnMapping(),
                    current.categories(),
                    currentRules,
                    recalculated,
                    current.pendingOperations(),
                    current.matchings()
            ), null);
        });
    }

    // ---------------------------------------------------------------------------
    // Opérations en attente
    // ---------------------------------------------------------------------------

    @Override
    public Map<String, Object> getPendingOperations() {
        BankImportModel current = bankReader.getBankImport();
        Map<String, String> transactionAccountIds = new HashMap<>();
        Map<String, String> pendingOperationAccountIds = new HashMap<>();
        collectAccountIds(transactionAccountIds, pendingOperationAccountIds);
        return bankImportMapper.toPendingOperationsResponseMap(
                current,
                budgetReader.getCharges(),
                budgetReader.getIncomes(),
                budgetReader.getOneoffExpenses(),
                SettingsComposer.compose(
                        retirementSettingsReader.getRetirementSettings(), taxSettingsReader.getTaxSettings(),
                        tresorerieSettingsReader.getTresorerieSettings(), simulationSettingsReader.getSimulationSettings(),
                        economicAssumptionsReader.getEconomicAssumptions()),
                transactionAccountIds,
                pendingOperationAccountIds);
    }

    @Override
    public Map<String, Object> reconcilePendingOperations() {
        // SILO-213 (lot B, etape b) : lecture, calcul et ecriture sous le verrou du silo Banque.
        AutoMatchResultModel matchResult = bankImportCommandService.modifyBankImport(current -> {
            AutoMatchResultModel result = autoMatchByAccount(current);
            if (result.matchCount() <= 0) {
                return BankImportChange.unchanged(result);
            }
            return BankImportChange.write(new BankImportModel(
                    current.columnMapping(), current.categories(), current.rules(),
                    result.updatedTransactions(), result.updatedOperations(), current.matchings()
            ), result);
        });

        Map<String, Object> response = new HashMap<>();
        response.put("matchCount", matchResult.matchCount());
        response.put("needsReviewCount", matchResult.needsReviewCount());
        return response;
    }

    /**
     * CPT-12C (back/doc/architecture/35-backlog-comptes-courants-multiples.md, section 5) : le
     * rapprochement automatique se fait compte par compte, une operation en attente n'etant comparee
     * qu'aux transactions de son propre compte. Un compte clos reste traite (3.2 : ses operations
     * ouvertes doivent pouvoir se solder). Sans gestion de comptes, le rapprochement reste global.
     */
    private AutoMatchResultModel autoMatchByAccount(BankImportModel current) {
        List<Account> accounts = accountStore != null ? accountStore.findAll() : Collections.emptyList();
        if (accounts.isEmpty()) {
            return bankImportCalculationService.autoMatchPendingOperations(
                    current.pendingOperations(), current.transactions());
        }
        Map<String, String> transactionAccountIds = new HashMap<>();
        Map<String, String> pendingOperationAccountIds = new HashMap<>();
        collectAccountIds(transactionAccountIds, pendingOperationAccountIds);
        String fallbackAccountId = fallbackAccountId(accounts);

        Map<String, List<BankImportModel.PendingOperationModel>> operationsByAccount = current.pendingOperations()
                .stream()
                .collect(Collectors.groupingBy(
                        op -> pendingOperationAccountIds.getOrDefault(op.id(), fallbackAccountId),
                        LinkedHashMap::new, Collectors.toList()));

        Map<String, BankImportModel.PendingOperationModel> matchedOperations = new HashMap<>();
        Map<String, BankImportModel.BankTransactionModel> matchedTransactions = new HashMap<>();
        int matchCount = 0;
        int needsReviewCount = 0;
        for (Map.Entry<String, List<BankImportModel.PendingOperationModel>> entry : operationsByAccount.entrySet()) {
            String accountId = entry.getKey();
            // Une transaction deja liee a une operation d'un autre compte (deplacement ou reaffectation
            // apres pointage) ne doit pas etre liee une seconde fois.
            Set<String> linkedElsewhere = current.pendingOperations().stream()
                    .filter(op -> !accountId.equals(
                            pendingOperationAccountIds.getOrDefault(op.id(), fallbackAccountId)))
                    .map(BankImportModel.PendingOperationModel::linkedTxId)
                    .filter(Objects::nonNull)
                    .collect(Collectors.toSet());
            List<BankImportModel.BankTransactionModel> accountTransactions = current.transactions().stream()
                    .filter(tx -> accountId.equals(transactionAccountIds.getOrDefault(tx.id(), fallbackAccountId)))
                    .filter(tx -> !linkedElsewhere.contains(tx.id()))
                    .collect(Collectors.toList());

            AutoMatchResultModel partial = bankImportCalculationService.autoMatchPendingOperations(
                    entry.getValue(), accountTransactions);
            partial.updatedOperations().forEach(op -> matchedOperations.put(op.id(), op));
            partial.updatedTransactions().forEach(tx -> matchedTransactions.put(tx.id(), tx));
            matchCount += partial.matchCount();
            needsReviewCount += partial.needsReviewCount();
        }

        return new AutoMatchResultModel(
                matchCount,
                current.pendingOperations().stream()
                        .map(op -> matchedOperations.getOrDefault(op.id(), op))
                        .collect(Collectors.toList()),
                current.transactions().stream()
                        .map(tx -> matchedTransactions.getOrDefault(tx.id(), tx))
                        .collect(Collectors.toList()),
                needsReviewCount);
    }

    /** Meme regle de repli que la vue Pointage (CPT-12B) : compte principal, sinon premier compte actif. */
    private static String fallbackAccountId(List<Account> accounts) {
        return accounts.stream()
                .filter(a -> DEFAULT_ACCOUNT_ID.equals(a.id()))
                .findFirst()
                .or(() -> accounts.stream().filter(Account::isActif).findFirst())
                .orElse(accounts.get(0))
                .id();
    }

    @Override
    public void ignorePendingOperation(String operationId) {
        if (operationId == null || operationId.isBlank() || "null".equalsIgnoreCase(operationId)) {
            return;
        }
        bankImportCommandService.modifyBankImport(current -> {
            List<BankImportModel.PendingOperationModel> updatedOps = current.pendingOperations().stream()
                    .map(op -> op.id().equals(operationId)
                            ? new BankImportModel.PendingOperationModel(
                            op.id(), op.date(), op.expectedDate(), op.type(), op.refNumber(),
                            op.label(), op.amount(), op.categoryId(), "ignored", op.linkedTxId(),
                            op.clearedDate(), op.notes(), op.splits())
                            : op)
                    .collect(Collectors.toList());

            return BankImportChange.write(new BankImportModel(
                    current.columnMapping(), current.categories(), current.rules(),
                    current.transactions(), updatedOps, current.matchings()
            ), null);
        });
    }

    @Override
    public void unlinkPendingOperation(String operationId) {
        if (operationId == null || operationId.isBlank() || "null".equalsIgnoreCase(operationId)) {
            return;
        }
        bankImportCommandService.modifyBankImport(current -> {
            List<BankImportModel.PendingOperationModel> updatedOps = current.pendingOperations().stream()
                    .map(op -> op.id().equals(operationId)
                            ? new BankImportModel.PendingOperationModel(
                            op.id(), op.date(), op.expectedDate(), op.type(), op.refNumber(),
                            op.label(), op.amount(), op.categoryId(), "pending", null,
                            null, op.notes(), op.splits(), op.budgetLineId())
                            : op)
                    .collect(Collectors.toList());

            return BankImportChange.write(new BankImportModel(
                    current.columnMapping(), current.categories(), current.rules(),
                    current.transactions(), updatedOps, current.matchings()
            ), null);
        });
    }

    /**
     * CPT-11C (back/doc/architecture/35-backlog-comptes-courants-multiples.md, section 3.5) : voir la
     * javadoc de {@link BankPointageUseCase#changePendingOperationAccount}. Même validation du compte
     * cible que {@link #moveTransactionsToAccount} (CPT-10), sans détection de doublon ni calcul de
     * conflit : délègue directement à {@link BankImportCommandService#assignAccountToPendingOperations}
     * (CPT-11B).
     */
    @Override
    public void changePendingOperationAccount(List<String> pendingOperationIds, String targetAccountId) {
        if (pendingOperationIds == null || pendingOperationIds.isEmpty()) {
            return;
        }
        if (accountStore == null) {
            throw new IllegalStateException("Gestion des comptes non disponible");
        }
        if (targetAccountId == null || targetAccountId.isBlank()) {
            throw new IllegalArgumentException("Compte cible inconnu : " + targetAccountId);
        }
        accountStore.findById(targetAccountId)
                .orElseThrow(() -> new IllegalArgumentException("Compte cible inconnu : " + targetAccountId));

        bankImportCommandService.assignAccountToPendingOperations(pendingOperationIds, targetAccountId);
    }

    @Override
    public Map<String, Object> importPendingCB(
            List<List<String>> rawRows, List<String> colRoles, String dateFormat, boolean usePurchaseDate,
            String accountId) {
        // CPT-12C : avec un compte cible, les doublons ne sont cherches que parmi les operations de ce
        // compte, et les operations creees y sont rattachees. Sans compte : comportement anterieur.
        boolean scoped = accountStore != null && accountId != null && !accountId.isBlank();
        if (scoped) {
            Account account = accountStore.findById(accountId)
                    .orElseThrow(() -> new IllegalArgumentException("Compte cible inconnu : " + accountId));
            if (!account.isActif()) {
                throw new IllegalArgumentException(
                        "Le compte \"" + account.label() + "\" est clos : import impossible.");
            }
        }

        // SILO-213 (lot B, etape b2) : lecture, calcul et ecriture sous le verrou du silo Banque.
        PendingImportSummaryModel summary = bankImportCommandService.modifyBankImport(current -> {
            PendingImportSummaryModel result = bankImportCalculationService.importPendingCB(
                    rawRows,
                    colRoles,
                    dateFormat,
                    usePurchaseDate,
                    scoped ? pendingOperationsOfAccount(current, accountId) : current.pendingOperations(),
                    current.rules()
            );
            if (result.newOperations().isEmpty()) {
                return BankImportChange.unchanged(result);
            }
            List<BankImportModel.PendingOperationModel> allPending = new ArrayList<>(current.pendingOperations());
            allPending.addAll(result.newOperations());
            return BankImportChange.write(new BankImportModel(
                    current.columnMapping(), current.categories(), current.rules(),
                    current.transactions(), allPending, current.matchings()
            ), result);
        });

        // Hors du verrou d'ecriture principal, comme pour les transactions (CPT-07).
        if (scoped && !summary.newOperations().isEmpty()) {
            bankImportCommandService.assignAccountToPendingOperations(
                    summary.newOperations().stream().map(BankImportModel.PendingOperationModel::id).toList(),
                    accountId);
        }

        return bankImportMapper.toPendingImportSummaryMap(summary);
    }

    /** Operations en attente d'un compte, les lignes sans compte connu revenant au compte de repli. */
    private List<BankImportModel.PendingOperationModel> pendingOperationsOfAccount(
            BankImportModel current, String accountId) {
        Map<String, String> pendingOperationAccountIds = new HashMap<>();
        collectAccountIds(new HashMap<>(), pendingOperationAccountIds);
        String fallbackAccountId = fallbackAccountId(accountStore.findAll());
        return current.pendingOperations().stream()
                .filter(op -> accountId.equals(pendingOperationAccountIds.getOrDefault(op.id(), fallbackAccountId)))
                .collect(Collectors.toList());
    }

    @Override
    public void mergePendingOperation(String manualOpId, Map<String, Object> bankOp) {
        if (manualOpId == null || manualOpId.isBlank()) {
            return;
        }
        BankImportModel.PendingOperationModel bankOpModel = bankImportMapper.toPendingOperationModel(bankOp);

        bankImportCommandService.modifyBankImport(current -> {
            List<BankImportModel.PendingOperationModel> mergedList = bankImportCalculationService.mergePendingOperation(
                    manualOpId,
                    bankOpModel,
                    current.pendingOperations()
            );

            return BankImportChange.write(new BankImportModel(
                    current.columnMapping(), current.categories(), current.rules(),
                    current.transactions(), mergedList, current.matchings()
            ), null);
        });
    }

    @Override
    public void forceImportPendingOperation(Map<String, Object> operation) {
        BankImportModel.PendingOperationModel op = bankImportMapper.toPendingOperationModel(operation);
        if (op == null) {
            return;
        }

        bankImportCommandService.modifyBankImport(current -> {
            BankImportModel.PendingOperationModel resolvedOp = op;
            if ((op.categoryId() == null || op.categoryId().isBlank()) && (op.splits() == null || op.splits().isEmpty())) {
                List<BankImportModel.PendingOperationModel> rulesApplied = bankImportCalculationService.applyRulesToPendingOperations(
                        List.of(op), current.rules()
                );
                if (!rulesApplied.isEmpty()) {
                    resolvedOp = rulesApplied.get(0);
                }
            }
            final BankImportModel.PendingOperationModel opToAdd = resolvedOp;

            List<BankImportModel.PendingOperationModel> updatedList = new ArrayList<>(current.pendingOperations());
            updatedList.removeIf(existing -> existing.id().equals(opToAdd.id()));
            updatedList.add(opToAdd);

            return BankImportChange.write(new BankImportModel(
                    current.columnMapping(), current.categories(), current.rules(),
                    current.transactions(), updatedList, current.matchings()
            ), null);
        });
    }

    @Override
    public List<Map<String, Object>> getTreasuryImportPreview(String monthISO) {
        List<ChargeModel> eligible = TreasuryImportEligibilityFactory.eligibleChargesForImport(
                monthISO, budgetReader.getCharges(), bankReader.getBankImport().pendingOperations());
        return eligible.stream().map(bankImportMapper::toChargeMap).collect(Collectors.toList());
    }

    @Override
    public Map<String, Object> importTreasuryCharges(String monthISO, List<String> chargeIds) {
        List<String> requested = chargeIds != null ? chargeIds : Collections.emptyList();

        return bankImportCommandService.modifyBankImport(current -> {
            Map<String, ChargeModel> eligibleById = TreasuryImportEligibilityFactory
                    .eligibleChargesForImport(monthISO, budgetReader.getCharges(), current.pendingOperations())
                    .stream().collect(Collectors.toMap(ChargeModel::id, c -> c));

            String opDate = TreasuryImportEligibilityFactory.resolveImportDate(monthISO, LocalDate.now());
            List<BankImportModel.PendingOperationModel> created = new ArrayList<>();
            List<Map<String, Object>> imported = new ArrayList<>();
            List<String> skipped = new ArrayList<>();
            for (String chargeId : requested) {
                ChargeModel charge = eligibleById.get(chargeId);
                if (charge == null) {
                    skipped.add(chargeId);
                    continue;
                }
                BankImportModel.PendingOperationModel op = new BankImportModel.PendingOperationModel(
                        UUID.randomUUID().toString(), opDate, opDate, "prelevement", "", charge.label(),
                        charge.getAmountPerDueOccurrence().negate(), charge.categoryId(), "pending", null,
                        null, "", Collections.emptyList(), charge.id(),
                        TreasuryImportEligibilityFactory.TREASURY_IMPORT_ORIGIN);
                created.add(op);
                imported.add(bankImportMapper.toPendingOperationMap(op));
            }

            Map<String, Object> summary = new LinkedHashMap<>();
            summary.put("imported", imported);
            summary.put("skipped", skipped);

            if (created.isEmpty()) {
                return BankImportChange.unchanged(summary);
            }
            List<BankImportModel.PendingOperationModel> updatedOps = new ArrayList<>(current.pendingOperations());
            updatedOps.addAll(created);
            return BankImportChange.write(new BankImportModel(
                    current.columnMapping(), current.categories(), current.rules(),
                    current.transactions(), updatedOps, current.matchings()
            ), summary);
        });
    }

    // ---------------------------------------------------------------------------
    // Pointage
    // ---------------------------------------------------------------------------

    @Override
    public Map<String, Object> getPointage() {
        BankImportModel bankImport = bankReader.getBankImport();

        PointageModel internalModel = new PointageModel(
                bankImport.transactions(),
                bankImport.categories(),
                bankImport.matchings(),
                budgetReader.getCharges(),
                budgetReader.getIncomes(),
                patrimoineReader.getPlacements(),
                SettingsComposer.compose(
                        retirementSettingsReader.getRetirementSettings(), taxSettingsReader.getTaxSettings(),
                        tresorerieSettingsReader.getTresorerieSettings(), simulationSettingsReader.getSimulationSettings(),
                        economicAssumptionsReader.getEconomicAssumptions())
        );

        Map<String, Object> response = new HashMap<>(pointageMapper.toPointageResponseMap(internalModel));
        if (bankProvisionStore != null) {
            response.put("provisions", bankProvisionStore.getAllProvisions().stream()
                    .map(p -> Map.of("month", p.monthISO(), "budgetLineId", p.budgetLineId(), "provisioned", p.provisioned()))
                    .toList());
        }
        return response;
    }

    @Override
    public void savePointageMatching(String monthISO, Object matchingLinksBody) {
        if (monthISO == null || monthISO.isBlank()) {
            throw new IllegalArgumentException("Le paramètre monthISO ne peut être vide.");
        }

        List<BankImportModel.MatchingLinkModel> newLinks = pointageMapper.toMatchingLinks(matchingLinksBody);
        // perf-pointage-01 : ecriture ciblee du seul mois concerne (3 tables de rapprochement), sans lire ni
        // reecrire les 10 tables du silo Banque/Pointage comme le faisait modifyBankImport + updateMatchingForMonth.
        bankImportCommandService.replaceMatchingForMonth(monthISO, newLinks);
    }

    @Override
    public boolean setPointageProvision(String monthISO, String budgetLineId, Boolean provisioned) {
        if (monthISO == null || monthISO.isBlank()) {
            throw new IllegalArgumentException("Le paramètre monthISO ne peut être vide.");
        }
        if (budgetLineId == null || budgetLineId.isBlank()) {
            throw new IllegalArgumentException("L'identifiant de la ligne budgétaire ne peut pas être vide.");
        }
        if (bankProvisionStore == null) {
            return provisioned != null && provisioned;
        }
        if (provisioned != null) {
            bankProvisionStore.setProvision(monthISO, budgetLineId, provisioned);
            return provisioned;
        } else {
            return bankProvisionStore.toggleProvision(monthISO, budgetLineId);
        }
    }

    // ---------------------------------------------------------------------------
    // Comptes courants (CPT-01 à CPT-04)
    // ---------------------------------------------------------------------------

    @Override
    public List<Map<String, Object>> getAccounts() {
        return accountStore.findAll().stream().map(this::toAccountMap).collect(Collectors.toList());
    }

    @Override
    public Map<String, Object> createAccount(String label) {
        return toAccountMap(accountStore.create(label));
    }

    @Override
    public void renameAccount(String accountId, String label) {
        try {
            accountStore.rename(accountId, label);
        } catch (IllegalArgumentException e) {
            throw new BankLigneNotFoundException("Compte introuvable : " + accountId);
        }
    }

    @Override
    public void closeAccount(String accountId) {
        try {
            accountStore.close(accountId);
        } catch (IllegalArgumentException e) {
            throw new BankLigneNotFoundException("Compte introuvable : " + accountId);
        }
        ensureAtLeastOneActiveAccount();
    }

    /**
     * CPT-22 (back/doc/architecture/35-backlog-comptes-courants-multiples.md, section 3.2) : il doit
     * toujours exister au moins un compte actif, pour qu'un import (manuel ou automatique) ait
     * toujours une cible possible. La clôture elle-même reste toujours autorisée, y compris sur le
     * dernier compte actif restant ; c'est seulement après coup qu'un nouveau compte actif est créé,
     * vide et sans réglage de solde (même état qu'une création manuelle, CPT-03/CPT-04).
     */
    private void ensureAtLeastOneActiveAccount() {
        boolean hasActiveAccount = accountStore.findAll().stream().anyMatch(Account::isActif);
        if (!hasActiveAccount) {
            accountStore.create(AUTO_CREATED_ACCOUNT_LABEL);
        }
    }

    @Override
    public void reopenAccount(String accountId) {
        try {
            accountStore.reopen(accountId);
        } catch (IllegalArgumentException e) {
            throw new BankLigneNotFoundException("Compte introuvable : " + accountId);
        }
    }

    @Override
    public void updateAccountBalanceSettings(String accountId, BigDecimal initialBalance, String pivotDate,
            String pivotMode, BigDecimal balanceAtPivotDate) {
        try {
            accountStore.updateBalanceSettings(accountId, initialBalance, pivotDate, pivotMode, balanceAtPivotDate);
        } catch (IllegalArgumentException e) {
            throw new BankLigneNotFoundException("Compte introuvable : " + accountId);
        }
    }

    private Map<String, Object> toAccountMap(Account account) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", account.id());
        map.put("label", account.label());
        map.put("status", account.status());
        map.put("initialBalance", account.initialBalance());
        map.put("pivotDate", account.pivotDate());
        map.put("pivotMode", account.pivotMode());
        map.put("balanceAtPivotDate", account.balanceAtPivotDate());
        return map;
    }
}