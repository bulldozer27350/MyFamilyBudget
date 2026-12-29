package com.moe.myfamilybudget.web.service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.bind.annotation.RestController;

import com.moe.myfamilybudget.api.controller.ComptesApi;
import com.moe.myfamilybudget.api.model.AccountBalanceSettingsRequestDto;
import com.moe.myfamilybudget.api.model.AccountDto;
import com.moe.myfamilybudget.api.model.CreateAccountRequestDto;
import com.moe.myfamilybudget.api.model.RenameAccountRequestDto;
import com.moe.myfamilybudget.application.usecase.bankpointage.BankLigneNotFoundException;
import com.moe.myfamilybudget.application.usecase.bankpointage.BankPointageUseCase;

/**
 * Contrôleur REST implémentant le contrat OpenAPI ComptesApi (Tag: Comptes), CPT-04
 * (back/doc/architecture/35-backlog-comptes-courants-multiples.md).
 *
 * <p>Même gabarit que {@link PendingOperationsServiceImpl} : extraction/conversion vers le monde
 * HTTP uniquement ({@link ResponseEntity}, {@link AccountDto}), la composition et l'écriture sont
 * portées par {@link BankPointageUseCase} (section 3.1 du document 35 : la gestion des comptes est
 * exposée depuis ce même cas d'usage, au même titre que l'import et le pointage).
 */
@Service
@RestController
public class AccountServiceImpl implements ComptesApi {

    private final BankPointageUseCase bankPointageUseCase;

    public AccountServiceImpl(BankPointageUseCase bankPointageUseCase) {
        this.bankPointageUseCase = bankPointageUseCase;
    }

    @Override
    public ResponseEntity<List<AccountDto>> getAccounts() {
        List<AccountDto> dtos = bankPointageUseCase.getAccounts().stream()
                .map(this::toDto)
                .collect(Collectors.toList());
        return ResponseEntity.ok(dtos);
    }

    @Override
    public ResponseEntity<AccountDto> createAccount(CreateAccountRequestDto body) {
        if (body == null || body.getLabel() == null || body.getLabel().isBlank()) {
            return ResponseEntity.badRequest().build();
        }
        Map<String, Object> created = bankPointageUseCase.createAccount(body.getLabel());
        return ResponseEntity.status(HttpStatus.CREATED).body(toDto(created));
    }

    @Override
    public ResponseEntity<Void> renameAccount(String accountId, RenameAccountRequestDto body) {
        if (body == null || body.getLabel() == null || body.getLabel().isBlank()) {
            return ResponseEntity.badRequest().build();
        }
        try {
            bankPointageUseCase.renameAccount(accountId, body.getLabel());
        } catch (BankLigneNotFoundException e) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok().build();
    }

    @Override
    public ResponseEntity<Void> closeAccount(String accountId) {
        try {
            bankPointageUseCase.closeAccount(accountId);
        } catch (BankLigneNotFoundException e) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok().build();
    }

    @Override
    public ResponseEntity<Void> reopenAccount(String accountId) {
        try {
            bankPointageUseCase.reopenAccount(accountId);
        } catch (BankLigneNotFoundException e) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok().build();
    }

    @Override
    public ResponseEntity<Void> updateAccountBalanceSettings(String accountId, AccountBalanceSettingsRequestDto body) {
        try {
            bankPointageUseCase.updateAccountBalanceSettings(accountId,
                    body != null ? body.getInitialBalance() : null,
                    body != null ? body.getPivotDate() : null,
                    body != null && body.getPivotMode() != null ? body.getPivotMode().getValue() : null,
                    body != null ? body.getBalanceAtPivotDate() : null);
        } catch (BankLigneNotFoundException e) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok().build();
    }

    private AccountDto toDto(Map<String, Object> map) {
        AccountDto dto = new AccountDto();
        dto.setId((String) map.get("id"));
        dto.setLabel((String) map.get("label"));
        String status = (String) map.get("status");
        dto.setStatus(status != null ? AccountDto.StatusEnum.fromValue(status) : null);
        dto.setInitialBalance((BigDecimal) map.get("initialBalance"));
        dto.setPivotDate((String) map.get("pivotDate"));
        String pivotMode = (String) map.get("pivotMode");
        dto.setPivotMode(pivotMode != null ? AccountDto.PivotModeEnum.fromValue(pivotMode) : null);
        dto.setBalanceAtPivotDate((BigDecimal) map.get("balanceAtPivotDate"));
        return dto;
    }
}