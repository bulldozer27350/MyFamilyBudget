package com.moe.myfamilybudget.application.usecase;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.moe.myfamilybudget.api.model.AccountDto;
import com.moe.myfamilybudget.api.model.BankImportDto;
import com.moe.myfamilybudget.api.model.BankImportMatchingDto;
import com.moe.myfamilybudget.api.model.BankImportMatchingLinkDto;
import com.moe.myfamilybudget.api.model.BankTransactionDto;
import com.moe.myfamilybudget.api.model.BudgetDataDto;
import com.moe.myfamilybudget.api.model.PendingOperationDto;
import com.moe.myfamilybudget.application.port.MutationSilo;
import com.moe.myfamilybudget.application.port.SiloMutationLock;
import com.moe.myfamilybudget.application.port.TransactionRunner;
import com.moe.myfamilybudget.application.snapshot.GlobalBudgetSnapshotService;
import com.moe.myfamilybudget.application.usecase.system.BudgetImportAnalysis;
import com.moe.myfamilybudget.application.usecase.system.BudgetImportUseCase;
import com.moe.myfamilybudget.domain.bankpointage.model.Account;
import com.moe.myfamilybudget.domain.bankpointage.port.AccountStore;
import com.moe.myfamilybudget.domain.bankpointage.port.BankReader;

/**
 * CPT-21B : prépare la sauvegarde (comptes à créer, lignes à écarter, compte de repli) puis délègue
 * l'écriture à {@link GlobalBudgetSnapshotService#importSnapshot}, dans la même transaction.
 *
 * <p>Une ligne est « sans compte » si elle ne désigne ni un compte de la base ni un compte de la
 * sauvegarde, et n'est pas déjà rattachée en base (le rattachement existant est alors conservé).
 */
@Service
public class DefaultBudgetImportUseCase implements BudgetImportUseCase {

    private final SiloMutationLock siloMutationLock;
    private final TransactionRunner transactionRunner;
    private final AccountStore accountStore;
    private final BankReader bankReader;
    private final GlobalBudgetSnapshotService snapshotService;
    private final ObjectMapper objectMapper;

    public DefaultBudgetImportUseCase(SiloMutationLock siloMutationLock, TransactionRunner transactionRunner,
            AccountStore accountStore, BankReader bankReader, GlobalBudgetSnapshotService snapshotService,
            ObjectMapper objectMapper) {
        this.siloMutationLock = siloMutationLock;
        this.transactionRunner = transactionRunner;
        this.accountStore = accountStore;
        this.bankReader = bankReader;
        this.snapshotService = snapshotService;
        this.objectMapper = objectMapper;
    }

    @Override
    public BudgetImportAnalysis analyze(Map<String, Object> snapshot) {
        return toAnalysis(inspect(toDto(snapshot)));
    }

    @Override
    @SuppressWarnings("unchecked")
    public Map<String, Object> importWithAccountChoices(Map<String, Object> snapshot,
            List<String> accountIdsToImport, String fallbackAccountId) {
        BudgetDataDto body = toDto(snapshot);
        BudgetDataDto result = transactionRunner.inTransaction(() -> {
            siloMutationLock.lockForCurrentTransaction(EnumSet.allOf(MutationSilo.class));
            Inspection inspection = inspect(body);

            Set<String> toImport = accountIdsToImport == null ? Set.of() : new HashSet<>(accountIdsToImport);
            if (!inspection.unknownAccounts().keySet().containsAll(toImport)) {
                throw new IllegalArgumentException(
                        "Un compte à importer est absent de la sauvegarde ou existe déjà.");
            }
            // Toutes les vérifications précèdent la première écriture.
            String target = resolveFallback(inspection, toImport, fallbackAccountId);
            List<Account> accountsToCreate = inspection.unknownAccounts().values().stream()
                    .filter(a -> toImport.contains(a.getId()))
                    .map(DefaultBudgetImportUseCase::toAccount)
                    .collect(Collectors.toList());

            Set<String> ignored = new HashSet<>(inspection.unknownAccounts().keySet());
            ignored.removeAll(toImport);
            excludeIgnoredLines(body.getBankImport(), ignored);
            if (target != null) {
                inspection.unassignedTransactions().forEach(t -> t.setAccountId(target));
                inspection.unassignedPendingOperations().forEach(o -> o.setAccountId(target));
            }

            accountsToCreate.forEach(accountStore::restore);
            return snapshotService.importSnapshot(body);
        });
        return objectMapper.convertValue(result, Map.class);
    }

    /** État de la sauvegarde au regard de la base. */
    private record Inspection(
            Map<String, AccountDto> unknownAccounts,
            List<Account> existingAccounts,
            List<BankTransactionDto> unassignedTransactions,
            List<PendingOperationDto> unassignedPendingOperations,
            BankImportDto bankImport) {
    }

    private BudgetDataDto toDto(Map<String, Object> snapshot) {
        if (snapshot == null) {
            throw new IllegalArgumentException("Sauvegarde absente.");
        }
        return objectMapper.convertValue(snapshot, BudgetDataDto.class);
    }

    private Inspection inspect(BudgetDataDto body) {
        List<Account> existing = accountStore.findAll();
        Set<String> existingIds = existing.stream().map(Account::id).collect(Collectors.toSet());
        BankImportDto bankImport = body.getBankImport();

        Map<String, AccountDto> unknown = new LinkedHashMap<>();
        if (bankImport != null && bankImport.getAccounts() != null) {
            for (AccountDto account : bankImport.getAccounts()) {
                String id = account.getId();
                if (id != null && !id.isBlank() && !existingIds.contains(id)) {
                    unknown.put(id, account);
                }
            }
        }

        Set<String> attachedTransactionIds = new HashSet<>();
        Set<String> attachedPendingOperationIds = new HashSet<>();
        for (Account account : existing) {
            bankReader.findTransactionsByAccount(account.id()).forEach(t -> attachedTransactionIds.add(t.id()));
            bankReader.findPendingOperationsByAccount(account.id())
                    .forEach(o -> attachedPendingOperationIds.add(o.id()));
        }

        List<BankTransactionDto> unassignedTransactions = new ArrayList<>();
        List<PendingOperationDto> unassignedPendingOperations = new ArrayList<>();
        if (bankImport != null && bankImport.getTransactions() != null) {
            for (BankTransactionDto transaction : bankImport.getTransactions()) {
                // Le rattachement après écriture se fait par identifiant : il en faut un.
                if (transaction.getId() == null || transaction.getId().isBlank()) {
                    transaction.setId(newLineId());
                }
                if (!isKnown(transaction.getAccountId(), existingIds, unknown.keySet())
                        && !attachedTransactionIds.contains(transaction.getId())) {
                    unassignedTransactions.add(transaction);
                }
            }
        }
        if (bankImport != null && bankImport.getPendingOperations() != null) {
            for (PendingOperationDto operation : bankImport.getPendingOperations()) {
                if (operation.getId() == null || operation.getId().isBlank()) {
                    operation.setId(newLineId());
                }
                if (!isKnown(operation.getAccountId(), existingIds, unknown.keySet())
                        && !attachedPendingOperationIds.contains(operation.getId())) {
                    unassignedPendingOperations.add(operation);
                }
            }
        }
        return new Inspection(unknown, existing, unassignedTransactions, unassignedPendingOperations, bankImport);
    }

    private static boolean isKnown(String accountId, Set<String> existingIds, Set<String> unknownIds) {
        return accountId != null && (existingIds.contains(accountId) || unknownIds.contains(accountId));
    }

    private static String newLineId() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    private BudgetImportAnalysis toAnalysis(Inspection inspection) {
        BankImportDto bankImport = inspection.bankImport();
        List<BudgetImportAnalysis.UnknownAccount> unknownAccounts = inspection.unknownAccounts().values().stream()
                .map(a -> new BudgetImportAnalysis.UnknownAccount(a.getId(), a.getLabel(),
                        bankImport.getTransactions() == null ? 0 : (int) bankImport.getTransactions().stream()
                                .filter(t -> Objects.equals(a.getId(), t.getAccountId())).count(),
                        bankImport.getPendingOperations() == null ? 0
                                : (int) bankImport.getPendingOperations().stream()
                                        .filter(o -> Objects.equals(a.getId(), o.getAccountId())).count()))
                .collect(Collectors.toList());
        boolean hasCandidate = !inspection.existingAccounts().isEmpty() || !unknownAccounts.isEmpty();
        boolean required = hasUnassignedLines(inspection) && singleActiveAccount(inspection) == null && hasCandidate;
        return new BudgetImportAnalysis(unknownAccounts, required, inspection.unassignedTransactions().size(),
                inspection.unassignedPendingOperations().size());
    }

    private static boolean hasUnassignedLines(Inspection inspection) {
        return !inspection.unassignedTransactions().isEmpty() || !inspection.unassignedPendingOperations().isEmpty();
    }

    /** Identifiant du seul compte actif de la base, {@code null} s'il y en a zéro ou plusieurs. */
    private static String singleActiveAccount(Inspection inspection) {
        List<Account> active = inspection.existingAccounts().stream().filter(Account::isActif)
                .collect(Collectors.toList());
        return active.size() == 1 ? active.get(0).id() : null;
    }

    /**
     * Compte des lignes sans compte : la désignation de l'utilisateur, sinon le seul compte actif de la
     * base. {@code null} s'il n'existe aucun compte possible : les lignes restent sans compte.
     */
    private static String resolveFallback(Inspection inspection, Set<String> toImport, String fallbackAccountId) {
        Set<String> candidates = inspection.existingAccounts().stream().map(Account::id)
                .collect(Collectors.toSet());
        candidates.addAll(toImport);
        if (fallbackAccountId != null && !fallbackAccountId.isBlank()) {
            if (!candidates.contains(fallbackAccountId)) {
                throw new IllegalArgumentException("Compte de repli inconnu : " + fallbackAccountId);
            }
            return fallbackAccountId;
        }
        String single = singleActiveAccount(inspection);
        if (single != null) {
            return single;
        }
        if (hasUnassignedLines(inspection) && !candidates.isEmpty()) {
            throw new IllegalArgumentException("Des lignes sont sans compte : désignez le compte à utiliser.");
        }
        return null;
    }

    /** Un compte importé est toujours actif (section 3.8). */
    private static Account toAccount(AccountDto dto) {
        if (dto.getLabel() == null || dto.getLabel().isBlank()) {
            throw new IllegalArgumentException("Compte sans libellé dans la sauvegarde : " + dto.getId());
        }
        return new Account(dto.getId(), dto.getLabel(), Account.STATUS_ACTIF, dto.getInitialBalance(),
                dto.getPivotDate(), dto.getPivotMode() != null ? dto.getPivotMode().getValue() : null,
                dto.getBalanceAtPivotDate());
    }

    /** Retire les lignes des comptes ignorés, et les références de pointage vers ces transactions. */
    private static void excludeIgnoredLines(BankImportDto bankImport, Set<String> ignored) {
        if (bankImport == null || ignored.isEmpty()) {
            return;
        }
        Set<String> removedTransactionIds = new HashSet<>();
        if (bankImport.getTransactions() != null) {
            List<BankTransactionDto> kept = new ArrayList<>();
            for (BankTransactionDto transaction : bankImport.getTransactions()) {
                if (transaction.getAccountId() != null && ignored.contains(transaction.getAccountId())) {
                    removedTransactionIds.add(transaction.getId());
                } else {
                    kept.add(transaction);
                }
            }
            bankImport.setTransactions(kept);
        }
        if (bankImport.getPendingOperations() != null) {
            List<PendingOperationDto> kept = bankImport.getPendingOperations().stream()
                    .filter(o -> o.getAccountId() == null || !ignored.contains(o.getAccountId()))
                    .collect(Collectors.toList());
            kept.stream()
                    .filter(o -> o.getLinkedTxId() != null && removedTransactionIds.contains(o.getLinkedTxId()))
                    .forEach(o -> o.setLinkedTxId(null));
            bankImport.setPendingOperations(kept);
        }
        if (bankImport.getMatchings() != null) {
            for (BankImportMatchingDto matching : bankImport.getMatchings()) {
                if (matching.getLinks() == null) {
                    continue;
                }
                List<BankImportMatchingLinkDto> links = new ArrayList<>();
                for (BankImportMatchingLinkDto link : matching.getLinks()) {
                    if (link.getTxIds() != null && link.getTxIds().stream().anyMatch(removedTransactionIds::contains)) {
                        List<String> txIds = link.getTxIds().stream()
                                .filter(id -> !removedTransactionIds.contains(id))
                                .collect(Collectors.toList());
                        if (txIds.isEmpty()) {
                            continue;
                        }
                        link.setTxIds(txIds);
                    }
                    links.add(link);
                }
                matching.setLinks(links);
            }
        }
    }
}
