package com.moe.myfamilybudget.application.snapshot;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.moe.myfamilybudget.domain.bankpointage.core.persistence.AccountEntity;
import com.moe.myfamilybudget.domain.bankpointage.core.persistence.AccountRepository;
import com.moe.myfamilybudget.domain.bankpointage.model.Account;
import com.moe.myfamilybudget.domain.bankpointage.model.BankImportModel;
import com.moe.myfamilybudget.domain.bankpointage.port.BankReader;

/** CPT-21B : analyse et import avec arbitrage sur les comptes. Base H2 dédiée. */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:cpt21b;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE")
@AutoConfigureMockMvc
@DisplayName("CPT-21B -- Import avec choix des comptes")
class BudgetImportAccountChoicesTest {

    private static final String ANALYZE = "/api/v1/budget/import/analyze";
    private static final String CONFIRM = "/api/v1/budget/import/confirm";

    @Autowired
    private GlobalBudgetSnapshotService snapshotService;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private BankReader bankReader;

    @BeforeEach
    void emptyDatabase() {
        snapshotService.reset();
        accountRepository.deleteAll();
    }

    @Test
    @DisplayName("analyse : liste les comptes inconnus et n'écrit rien")
    void analyzeListsUnknownAccountsWithoutWriting() throws Exception {
        send(ANALYZE, backup())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unknownAccounts[0].id").value("compte-a"))
                .andExpect(jsonPath("$.unknownAccounts[0].transactionCount").value(1))
                .andExpect(jsonPath("$.unassignedTransactionCount").value(1))
                .andExpect(jsonPath("$.fallbackAccountRequired").value(true));

        assertThat(accountRepository.count()).isZero();
        assertThat(bankReader.getBankImport().transactions()).isEmpty();
    }

    @Test
    @DisplayName("confirmation : crée le compte choisi avec son identifiant et y rattache le repli")
    void confirmCreatesChosenAccount() throws Exception {
        ObjectNode request = confirmRequest("compte-a");
        request.put("fallbackAccountId", "compte-a");

        send(CONFIRM, request).andExpect(status().isOk());

        assertThat(accountRepository.findAll()).extracting(AccountEntity::getId).containsExactly("compte-a");
        assertThat(bankReader.findTransactionsByAccount("compte-a"))
                .extracting(BankImportModel.BankTransactionModel::id)
                .containsExactlyInAnyOrder("tx_1", "tx_2");
    }

    @Test
    @DisplayName("confirmation : un compte ignoré n'est pas créé et ses lignes sont exclues")
    void confirmExcludesIgnoredAccount() throws Exception {
        send(CONFIRM, confirmRequest()).andExpect(status().isOk());

        assertThat(accountRepository.count()).isZero();
        assertThat(bankReader.getBankImport().transactions())
                .extracting(BankImportModel.BankTransactionModel::id)
                .containsExactly("tx_2");
    }

    @Test
    @DisplayName("confirmation : désignation manquante, 400 et aucune écriture")
    void confirmWithoutRequiredFallbackWritesNothing() throws Exception {
        send(CONFIRM, confirmRequest("compte-a")).andExpect(status().isBadRequest());

        assertThat(accountRepository.count()).isZero();
        assertThat(bankReader.getBankImport().transactions()).isEmpty();
    }

    @Test
    @DisplayName("confirmation : un seul compte actif en base, rattachement silencieux")
    void confirmAttachesToSingleActiveAccount() throws Exception {
        accountRepository.save(new AccountEntity("compte-base", "Compte principal", Account.STATUS_ACTIF,
                null, null, null, null));

        send(CONFIRM, confirmRequest()).andExpect(status().isOk());

        assertThat(bankReader.findTransactionsByAccount("compte-base"))
                .extracting(BankImportModel.BankTransactionModel::id)
                .containsExactly("tx_2");
    }

    /** Sauvegarde : un compte « compte-a », une transaction qui le désigne, une autre sans compte. */
    private ObjectNode backup() {
        ObjectNode root = objectMapper.valueToTree(snapshotService.export());
        ObjectNode bankImport = (ObjectNode) root.get("bankImport");
        bankImport.putArray("accounts").addObject()
                .put("id", "compte-a")
                .put("label", "Compte A")
                .put("status", Account.STATUS_ACTIF);
        var transactions = bankImport.putArray("transactions");
        transactions.addObject().put("id", "tx_1").put("date", "2026-01-15").put("label", "Une")
                .put("amount", new BigDecimal("-10.00")).put("accountId", "compte-a");
        transactions.addObject().put("id", "tx_2").put("date", "2026-01-16").put("label", "Deux")
                .put("amount", new BigDecimal("-20.00"));
        return root;
    }

    private ObjectNode confirmRequest(String... accountIdsToImport) {
        ObjectNode request = objectMapper.createObjectNode();
        request.set("budget", backup());
        var ids = request.putArray("accountIdsToImport");
        for (String id : accountIdsToImport) {
            ids.add(id);
        }
        return request;
    }

    private ResultActions send(String url, ObjectNode body) throws Exception {
        return mockMvc.perform(post(url).contextPath("/api/v1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsBytes(body)));
    }
}
