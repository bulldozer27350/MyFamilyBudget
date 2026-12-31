package com.moe.myfamilybudget.application.snapshot;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import com.moe.myfamilybudget.api.model.AccountDto;
import com.moe.myfamilybudget.api.model.BankImportDto;
import com.moe.myfamilybudget.api.model.BankTransactionDto;
import com.moe.myfamilybudget.api.model.BudgetDataDto;
import com.moe.myfamilybudget.api.model.PendingOperationDto;
import com.moe.myfamilybudget.application.mapper.BudgetFacadeView;
import com.moe.myfamilybudget.application.mapper.BudgetSnapshotFragments;
import com.moe.myfamilybudget.application.mapper.OverviewMapper;
import com.moe.myfamilybudget.application.port.MutationSilo;
import com.moe.myfamilybudget.application.port.SiloMutationLock;
import com.moe.myfamilybudget.application.port.TransactionRunner;
import com.moe.myfamilybudget.application.factory.PatrimoineTransferConverter;
import com.moe.myfamilybudget.application.settings.ObjectifsSettingsService;
import com.moe.myfamilybudget.domain.bankpointage.model.Account;
import com.moe.myfamilybudget.domain.bankpointage.model.BankImportModel;
import com.moe.myfamilybudget.domain.bankpointage.port.AccountStore;
import com.moe.myfamilybudget.domain.bankpointage.port.BankReader;
import com.moe.myfamilybudget.domain.bankpointage.port.BankSnapshotWriter;
import com.moe.myfamilybudget.domain.bankpointage.port.BankWriter;
import com.moe.myfamilybudget.domain.credit.port.LoanReader;
import com.moe.myfamilybudget.domain.credit.port.LoanSnapshotWriter;
import com.moe.myfamilybudget.domain.goals.port.GoalReader;
import com.moe.myfamilybudget.domain.goals.port.GoalSnapshotWriter;
import com.moe.myfamilybudget.domain.retirement.port.RetirementReader;
import com.moe.myfamilybudget.domain.retirement.port.RetirementSnapshotWriter;
import com.moe.myfamilybudget.domain.tax.port.TaxReader;
import com.moe.myfamilybudget.domain.tax.port.TaxSnapshotWriter;
import com.moe.myfamilybudget.domain.treasury.port.TresorerieSnapshotWriter;
import com.moe.myfamilybudget.domain.wealth.port.PatrimoineReader;
import com.moe.myfamilybudget.domain.wealth.port.PatrimoineSnapshotWriter;
import com.moe.myfamilybudget.domain.treasury.port.BudgetReader;
import com.moe.myfamilybudget.domain.settings.port.EconomicAssumptionsSnapshotWriter;
import com.moe.myfamilybudget.domain.settings.port.SimulationSettingsSnapshotWriter;
import com.moe.myfamilybudget.application.settings.SettingsComposer;
import com.moe.myfamilybudget.domain.retirement.port.RetirementSettingsReader;
import com.moe.myfamilybudget.domain.tax.port.TaxSettingsReader;
import com.moe.myfamilybudget.domain.treasury.port.TresorerieSettingsReader;
import com.moe.myfamilybudget.domain.settings.port.SimulationSettingsReader;
import com.moe.myfamilybudget.domain.settings.port.EconomicAssumptionsReader;

/**
 * Opérations transverses sur le budget complet : export ({@code GET /budget}), import
 * ({@code POST /budget/import}) et reset ({@code POST /budget/reset}). Aucun service métier local ne doit
 * passer par ici.
 *
 * <p>SILO-119 (lot B2) : plus aucun passage par {@code BudgetDataModel}. L'export assemble
 * {@link BudgetFacadeView} depuis les ports de lecture des silos ; l'import décompose le JSON en fragments
 * ({@link BudgetSnapshotFragments}) et appelle le port {@code replace} de chaque silo ; le reset appelle le
 * port {@code reset} de chaque silo. Le format JSON est inchangé.
 *
 * <p>VT-340 : import et reset écrivent dans plusieurs silos puis dans les paramètres Objectifs ; ils sont
 * transactionnels pour que l'échec d'une écriture annule les précédentes (base et cache mémoire). SILO-206 : les
 * verrous des silos écrits (tous, ici) sont pris en premier, via {@link SiloMutationLock}.
 *
 * <p>SILO-205 : la transaction est ouverte via le port {@link TransactionRunner} (plus d'{@code @Transactional}) ;
 * le verrou reste la première instruction exécutée dans la transaction.
 *
 * <p>R-52 : le bloc {@code settings} de l'export (contrat inchangé) est composé directement depuis les cinq
 * ports propriétaires ({@link SettingsComposer}), sans passer par {@code transition.port.SettingsReader}.
 */
@Service
public class GlobalBudgetSnapshotService {

    private static final Set<MutationSilo> ALL_SILOS = EnumSet.allOf(MutationSilo.class);

    private final SiloMutationLock siloMutationLock;
    private final TransactionRunner transactionRunner;
    private final OverviewMapper overviewMapper;
    private final ObjectifsSettingsService objectifsSettingsService;
    private final RetirementSettingsReader retirementSettingsReader;
    private final TaxSettingsReader taxSettingsReader;
    private final TresorerieSettingsReader tresorerieSettingsReader;
    private final SimulationSettingsReader simulationSettingsReader;
    private final EconomicAssumptionsReader economicAssumptionsReader;
    private final BudgetReader budgetReader;
    private final PatrimoineReader patrimoineReader;
    private final RetirementReader retirementReader;
    private final TaxReader taxReader;
    private final BankReader bankReader;
    private final AccountStore accountStore;
    private final LoanReader loanReader;
    private final GoalReader goalReader;
    private final RetirementSnapshotWriter retirementWriter;
    private final TaxSnapshotWriter taxWriter;
    private final TresorerieSnapshotWriter tresorerieWriter;
    private final SimulationSettingsSnapshotWriter simulationWriter;
    private final EconomicAssumptionsSnapshotWriter economicAssumptionsWriter;
    private final PatrimoineSnapshotWriter patrimoineWriter;
    private final LoanSnapshotWriter loanWriter;
    private final GoalSnapshotWriter goalWriter;
    private final BankSnapshotWriter bankWriter;
    private final BankWriter bankAccountWriter;

    public GlobalBudgetSnapshotService(
            SiloMutationLock siloMutationLock,
            OverviewMapper overviewMapper,
            ObjectifsSettingsService objectifsSettingsService,
            RetirementSettingsReader retirementSettingsReader,
            TaxSettingsReader taxSettingsReader,
            TresorerieSettingsReader tresorerieSettingsReader,
            SimulationSettingsReader simulationSettingsReader,
            EconomicAssumptionsReader economicAssumptionsReader,
            BudgetReader budgetReader,
            PatrimoineReader patrimoineReader,
            RetirementReader retirementReader,
            TaxReader taxReader,
            BankReader bankReader,
            AccountStore accountStore,
            LoanReader loanReader,
            GoalReader goalReader,
            RetirementSnapshotWriter retirementWriter,
            TaxSnapshotWriter taxWriter,
            TresorerieSnapshotWriter tresorerieWriter,
            SimulationSettingsSnapshotWriter simulationWriter,
            EconomicAssumptionsSnapshotWriter economicAssumptionsWriter,
            PatrimoineSnapshotWriter patrimoineWriter,
            LoanSnapshotWriter loanWriter,
            GoalSnapshotWriter goalWriter,
            BankSnapshotWriter bankWriter,
            BankWriter bankAccountWriter,
            TransactionRunner transactionRunner) {
        this.siloMutationLock = siloMutationLock;
        this.transactionRunner = transactionRunner;
        this.overviewMapper = overviewMapper;
        this.objectifsSettingsService = objectifsSettingsService;
        this.retirementSettingsReader = retirementSettingsReader;
        this.taxSettingsReader = taxSettingsReader;
        this.tresorerieSettingsReader = tresorerieSettingsReader;
        this.simulationSettingsReader = simulationSettingsReader;
        this.economicAssumptionsReader = economicAssumptionsReader;
        this.budgetReader = budgetReader;
        this.patrimoineReader = patrimoineReader;
        this.retirementReader = retirementReader;
        this.taxReader = taxReader;
        this.bankReader = bankReader;
        this.accountStore = accountStore;
        this.loanReader = loanReader;
        this.goalReader = goalReader;
        this.retirementWriter = retirementWriter;
        this.taxWriter = taxWriter;
        this.tresorerieWriter = tresorerieWriter;
        this.simulationWriter = simulationWriter;
        this.economicAssumptionsWriter = economicAssumptionsWriter;
        this.patrimoineWriter = patrimoineWriter;
        this.loanWriter = loanWriter;
        this.goalWriter = goalWriter;
        this.bankWriter = bankWriter;
        this.bankAccountWriter = bankAccountWriter;
    }

    /** Export du budget complet (lecture seule). */
    public BudgetDataDto export() {
        BudgetDataDto dto = overviewMapper.toBudgetDataDto(composeFacadeView());
        enrichBankImportWithAccounts(dto);
        return dto;
    }

    /**
     * Import du budget complet. Un corps {@code null} n'écrit rien et renvoie l'état courant.
     * Écrit chaque silo puis les paramètres Objectifs dans la même transaction.
     */
    public BudgetDataDto importSnapshot(BudgetDataDto body) {
        return transactionRunner.inTransaction(() -> {
            if (body != null) {
                siloMutationLock.lockForCurrentTransaction(ALL_SILOS);
                BudgetSnapshotFragments f = overviewMapper.toSnapshotFragments(body);
                retirementWriter.replace(f.retirementSettings(), f.retirement());
                taxWriter.replace(f.taxSettings(), f.taxChildren(), f.taxBrackets(), f.taxRateOverrides(),
                        f.taxActualOverrides());
                // DA-14 : les virements appartiennent au silo Tresorerie, ils sont donc ecrits avec lui.
                tresorerieWriter.replace(f.tresorerieSettings(), f.incomes(), f.charges(), f.oneoff(),
                        f.variableIncomes(), f.variableOverrides(),
                        PatrimoineTransferConverter.toBudget(f.transfers()));
                simulationWriter.replace(f.simulationSettings());
                economicAssumptionsWriter.replace(f.economicAssumptions());
                patrimoineWriter.replace(f.placements(), f.realEstate(), f.transfers(), f.assetCategories());
                loanWriter.replace(f.loans());
                goalWriter.replace(f.goals());
                bankWriter.replace(f.bankImport());
                reconcileAccountIdsOnImport(body.getBankImport());
                objectifsSettingsService.save(f.objectifsParameters());
            }
            return export();
        });
    }

    /**
     * Import d'un export venant d'un autre Workspace : recrée d'abord ses comptes courants (que
     * {@link #importSnapshot} ne crée jamais), dans la même transaction. Un compte de même libellé déjà
     * présent est réutilisé, pour qu'un second import ne duplique rien.
     */
    public BudgetDataDto importSnapshotRestoringAccounts(BudgetDataDto body) {
        return transactionRunner.inTransaction(() -> {
            siloMutationLock.lockForCurrentTransaction(ALL_SILOS);
            restoreAccounts(body.getBankImport());
            return importSnapshot(body);
        });
    }

    private void restoreAccounts(BankImportDto bankImport) {
        if (bankImport == null || bankImport.getAccounts() == null) {
            return;
        }
        Map<String, Account> existingByLabel = new HashMap<>();
        accountStore.findAll().forEach(a -> existingByLabel.putIfAbsent(a.label(), a));
        for (AccountDto dto : bankImport.getAccounts()) {
            if (dto.getLabel() == null || dto.getLabel().isBlank()) {
                throw new IllegalArgumentException("Compte sans libellé dans la sauvegarde : " + dto.getId());
            }
            String pivotMode = dto.getPivotMode() != null ? dto.getPivotMode().getValue() : null;
            Account match = existingByLabel.remove(dto.getLabel());
            if (match == null) {
                accountStore.restore(new Account(dto.getId(), dto.getLabel(),
                        dto.getStatus() != null ? dto.getStatus().getValue() : Account.STATUS_ACTIF,
                        dto.getInitialBalance(), dto.getPivotDate(), pivotMode, dto.getBalanceAtPivotDate()));
                continue;
            }
            accountStore.updateBalanceSettings(match.id(), dto.getInitialBalance(), dto.getPivotDate(),
                    pivotMode, dto.getBalanceAtPivotDate());
            if (bankImport.getTransactions() != null) {
                bankImport.getTransactions().stream()
                        .filter(t -> dto.getId() != null && dto.getId().equals(t.getAccountId()))
                        .forEach(t -> t.setAccountId(match.id()));
            }
            if (bankImport.getPendingOperations() != null) {
                bankImport.getPendingOperations().stream()
                        .filter(o -> dto.getId() != null && dto.getId().equals(o.getAccountId()))
                        .forEach(o -> o.setAccountId(match.id()));
            }
            dto.setId(match.id());
        }
    }

    /** Réinitialisation du budget complet et des paramètres Objectifs (même transaction). */
    public BudgetDataDto reset() {
        return transactionRunner.inTransaction(() -> {
            siloMutationLock.lockForCurrentTransaction(ALL_SILOS);
            retirementWriter.reset();
            taxWriter.reset();
            tresorerieWriter.reset();
            simulationWriter.reset();
            economicAssumptionsWriter.reset();
            patrimoineWriter.reset();
            loanWriter.reset();
            goalWriter.reset();
            bankWriter.reset();
            objectifsSettingsService.reset();
            return export();
        });
    }

    /** Vue de façade assemblée fragment par fragment depuis les ports de lecture (SILO-119, lot A). */
    private BudgetFacadeView composeFacadeView() {
        return new BudgetFacadeView(
                SettingsComposer.compose(
                        retirementSettingsReader.getRetirementSettings(), taxSettingsReader.getTaxSettings(),
                        tresorerieSettingsReader.getTresorerieSettings(), simulationSettingsReader.getSimulationSettings(),
                        economicAssumptionsReader.getEconomicAssumptions()),
                budgetReader.getIncomes(), budgetReader.getCharges(),
                patrimoineReader.getPlacements(), patrimoineReader.getRealEstate(), retirementReader.getRetirement(),
                taxReader.getTaxChildren(), taxReader.getTaxBrackets(), taxReader.getTaxRateOverrides(),
                taxReader.getTaxActualOverrides(), budgetReader.getOneoffExpenses(),
                PatrimoineTransferConverter.toBudget(patrimoineReader.getTransfers()),
                budgetReader.getVariableIncomes(), budgetReader.getVariableOverrides(), bankReader.getBankImport(),
                patrimoineReader.getAssetCategories(), loanReader.getLoans(), goalReader.getGoals(),
                objectifsSettingsService.current());
    }

    /**
     * CPT-21A (back/doc/architecture/35-backlog-comptes-courants-multiples.md, section 3.8) : ajoute
     * à l'export la liste des comptes et, sur chaque transaction/opération en attente, le compte
     * auquel elle est rattachée — même calcul que {@code GET /bank-import} (CPT-12A,
     * {@code StatementBankImportMapper}), ici appliqué à l'export complet. Fait après coup sur le
     * DTO déjà construit plutôt que dans {@link BudgetFacadeView}/{@link OverviewMapper}, pour ne pas
     * donner à ce mapper — partagé avec {@code /overview} et {@code /analyse} — une dépendance à
     * {@link AccountStore}/{@link BankReader#findTransactionsByAccount}.
     */
    private void enrichBankImportWithAccounts(BudgetDataDto dto) {
        BankImportDto bankImport = dto == null ? null : dto.getBankImport();
        if (bankImport == null) {
            return;
        }
        List<Account> accounts = accountStore.findAll();
        bankImport.setAccounts(accounts.stream().map(overviewMapper::toAccountDto).collect(Collectors.toList()));
        if (accounts.isEmpty()) {
            return;
        }
        Map<String, String> transactionAccountIds = new HashMap<>();
        Map<String, String> pendingOperationAccountIds = new HashMap<>();
        for (Account account : accounts) {
            for (BankImportModel.BankTransactionModel tx : bankReader.findTransactionsByAccount(account.id())) {
                transactionAccountIds.put(tx.id(), account.id());
            }
            for (BankImportModel.PendingOperationModel op : bankReader.findPendingOperationsByAccount(account.id())) {
                pendingOperationAccountIds.put(op.id(), account.id());
            }
        }
        if (bankImport.getTransactions() != null) {
            bankImport.getTransactions().forEach(t -> t.setAccountId(transactionAccountIds.get(t.getId())));
        }
        if (bankImport.getPendingOperations() != null) {
            bankImport.getPendingOperations().forEach(o -> o.setAccountId(pendingOperationAccountIds.get(o.getId())));
        }
    }

    /**
     * CPT-21A (section 3.8 du document 35) : réattribue, après le {@code replace} du silo Banque, les
     * transactions et opérations en attente importées au compte désigné par {@code accountId} dans le
     * JSON — uniquement quand ce compte existe déjà localement (même identifiant). Une transaction ou
     * opération dont le compte désigné est inconnu localement, ou qui n'en désigne aucun (sauvegarde
     * antérieure à CPT-21A), n'est volontairement pas touchée ici : ni compte créé, ni rattachement
     * deviné à sa place (cohérent avec le principe déjà posé en CPT-02 : un compte ne se crée jamais
     * implicitement). Ce choix revient à l'utilisateur, via l'import en deux temps de CPT-21B (section
     * 3.8, non livré).
     */
    private void reconcileAccountIdsOnImport(BankImportDto bankImport) {
        if (bankImport == null) {
            return;
        }
        List<BankTransactionDto> transactions = bankImport.getTransactions();
        List<PendingOperationDto> pendingOperations = bankImport.getPendingOperations();
        if ((transactions == null || transactions.isEmpty())
                && (pendingOperations == null || pendingOperations.isEmpty())) {
            return;
        }
        List<String> knownAccountIds = accountStore.findAll().stream().map(Account::id).collect(Collectors.toList());
        if (knownAccountIds.isEmpty()) {
            return;
        }
        if (transactions != null) {
            groupIdsByAccount(transactions, BankTransactionDto::getId, BankTransactionDto::getAccountId,
                    knownAccountIds)
                    .forEach((accountId, ids) -> bankAccountWriter.assignAccountToTransactions(ids, accountId));
        }
        if (pendingOperations != null) {
            groupIdsByAccount(pendingOperations, PendingOperationDto::getId, PendingOperationDto::getAccountId,
                    knownAccountIds)
                    .forEach((accountId, ids) -> bankAccountWriter.assignAccountToPendingOperations(ids, accountId));
        }
    }

    /** Regroupe les identifiants des lignes de {@code rows} par compte désigné, un seul appel par compte. */
    private <T> Map<String, List<String>> groupIdsByAccount(List<T> rows,
            Function<T, String> idOf, Function<T, String> accountIdOf, List<String> knownAccountIds) {
        Map<String, List<String>> idsByAccount = new HashMap<>();
        for (T row : rows) {
            String accountId = accountIdOf.apply(row);
            if (accountId == null || accountId.isBlank() || !knownAccountIds.contains(accountId)) {
                continue;
            }
            idsByAccount.computeIfAbsent(accountId, k -> new ArrayList<>()).add(idOf.apply(row));
        }
        return idsByAccount;
    }
}
