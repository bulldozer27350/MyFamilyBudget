package com.moe.myfamilybudget.web.service;

import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import com.moe.myfamilybudget.api.controller.SauvegardeComptesApi;
import com.moe.myfamilybudget.api.model.BudgetDataDto;
import com.moe.myfamilybudget.api.model.BudgetImportAnalysisDto;
import com.moe.myfamilybudget.api.model.BudgetImportConfirmRequestDto;
import com.moe.myfamilybudget.api.model.BudgetImportUnknownAccountDto;
import com.moe.myfamilybudget.application.usecase.system.BudgetImportAnalysis;
import com.moe.myfamilybudget.application.usecase.system.BudgetImportUseCase;
import com.moe.myfamilybudget.web.mapper.SystemeMapper;

/**
 * CPT-21B : façade REST de {@code /budget/import/analyze} et {@code /budget/import/confirm}.
 */
@RestController
public class SauvegardeComptesServiceImpl implements SauvegardeComptesApi {

    private final BudgetImportUseCase budgetImportUseCase;
    private final SystemeMapper mapper;

    public SauvegardeComptesServiceImpl(BudgetImportUseCase budgetImportUseCase, SystemeMapper mapper) {
        this.budgetImportUseCase = budgetImportUseCase;
        this.mapper = mapper;
    }

    @Override
    public ResponseEntity<BudgetImportAnalysisDto> analyzeBudgetImport(BudgetDataDto body) {
        return ResponseEntity.ok(toDto(budgetImportUseCase.analyze(mapper.toMap(body))));
    }

    @Override
    public ResponseEntity<BudgetDataDto> confirmBudgetImport(BudgetImportConfirmRequestDto request) {
        Map<String, Object> result = budgetImportUseCase.importWithAccountChoices(
                mapper.toMap(request.getBudget()), request.getAccountIdsToImport(), request.getFallbackAccountId());
        return ResponseEntity.ok(mapper.toDto(result));
    }

    private static BudgetImportAnalysisDto toDto(BudgetImportAnalysis analysis) {
        BudgetImportAnalysisDto dto = new BudgetImportAnalysisDto();
        dto.setUnknownAccounts(analysis.unknownAccounts().stream().map(account -> {
            BudgetImportUnknownAccountDto item = new BudgetImportUnknownAccountDto();
            item.setId(account.id());
            item.setLabel(account.label());
            item.setTransactionCount(account.transactionCount());
            item.setPendingOperationCount(account.pendingOperationCount());
            return item;
        }).toList());
        dto.setFallbackAccountRequired(analysis.fallbackAccountRequired());
        dto.setUnassignedTransactionCount(analysis.unassignedTransactionCount());
        dto.setUnassignedPendingOperationCount(analysis.unassignedPendingOperationCount());
        return dto;
    }
}
