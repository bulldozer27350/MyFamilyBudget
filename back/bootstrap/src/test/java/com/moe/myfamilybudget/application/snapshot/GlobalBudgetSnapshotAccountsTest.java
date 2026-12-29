package com.moe.myfamilybudget.application.snapshot;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.moe.myfamilybudget.api.model.AccountDto;
import com.moe.myfamilybudget.api.model.BankTransactionDto;
import com.moe.myfamilybudget.api.model.BudgetDataDto;
import com.moe.myfamilybudget.api.model.PendingOperationDto;
import com.moe.myfamilybudget.application.port.TransactionRunner;
import com.moe.myfamilybudget.domain.bankpointage.core.persistence.AccountEntity;
import com.moe.myfamilybudget.domain.bankpointage.core.persistence.AccountRepository;
import com.moe.myfamilybudget.domain.bankpointage.model.Account;
import com.moe.myfamilybudget.domain.bankpointage.model.BankImportModel;
import com.moe.myfamilybudget.domain.bankpointage.port.BankReader;
import com.moe.myfamilybudget.domain.bankpointage.port.BankSnapshotWriter;
import com.moe.myfamilybudget.domain.bankpointage.port.BankWriter;

/**
 * CPT-21A (back/doc/architecture/35-backlog-comptes-courants-multiples.md, section 3.8) : comptes et
 * rattachements dans l'export/import complet. Base H2 dédiée, comptes supprimés avant chaque test (le
 * reset du budget ne les touche pas).
 */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:cpt21a;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE")
@AutoConfigureMockMvc
@DisplayName("CPT-21A -- Comptes dans l'export/import complet")
class GlobalBudgetSnapshotAccountsTest {

    private static final String EXISTING = "compte-existant";
    private static final String OTHER = "compte-second";
    private static final String GHOST = "compte-fantome";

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

    @Autowired
    private BankWriter bankWriter;

    @Autowired
    private BankSnapshotWriter bankSnapshotWriter;

    @Autowired
    private TransactionRunner transactionRunner;

    @BeforeEach
    void emptyDatabase() {
        snapshotService.reset();
        accountRepository.deleteAll();
    }

    @Test
    @DisplayName("export : les deux comptes sont présents et accountId est posé sur les bonnes lignes")
    void exportCarriesAccountsAndAccountIds() {
        createAccount(EXISTING, "Compte principal");
        createAccount(OTHER, "Compte joint");
        seedBankData();

        BudgetDataDto exported = snapshotService.export();

        assertThat(exported.getBankImport().getAccounts())
                .extracting(AccountDto::getId)
                .containsExactlyInAnyOrder(EXISTING, OTHER);
        assertThat(transactionAccountIds(exported))
                .containsEntry("tx_1", EXISTING)
                .containsEntry("tx_2", EXISTING)
                .containsEntry("tx_3", null)
                .hasSize(3);
        assertThat(pendingOperationAccountIds(exported))
                .containsEntry("op_1", EXISTING)
                .hasSize(1);
    }

    @Test
    @DisplayName("import : une ligne désignant un compte existant y est rattachée")
    void importAttachesLinesToExistingAccount() throws Exception {
        createAccount(EXISTING, "Compte principal");

        importJson(budgetJson(EXISTING));

        assertThat(bankReader.findTransactionsByAccount(EXISTING))
                .extracting(BankImportModel.BankTransactionModel::id)
                .containsExactly("tx_1");
        assertThat(bankReader.findPendingOperationsByAccount(EXISTING))
                .extracting(BankImportModel.PendingOperationModel::id)
                .containsExactly("op_1");
        BudgetDataDto exported = snapshotService.export();
        assertThat(transactionAccountIds(exported)).containsEntry("tx_1", EXISTING);
        assertThat(pendingOperationAccountIds(exported)).containsEntry("op_1", EXISTING);
    }

    @Test
    @DisplayName("import : un compte inconnu est ignoré (ni erreur, ni rattachement, ni création)")
    void importIgnoresUnknownAccount() throws Exception {
        // Un compte existe : on ne passe donc pas par le raccourci « aucun compte en base ».
        createAccount(EXISTING, "Compte principal");

        importJson(budgetJson(GHOST));

        assertThat(accountRepository.findAll()).extracting(AccountEntity::getId).containsExactly(EXISTING);
        assertThat(bankReader.findTransactionsByAccount(GHOST)).isEmpty();
        assertThat(bankReader.findTransactionsByAccount(EXISTING)).isEmpty();
        assertThat(bankReader.findPendingOperationsByAccount(GHOST)).isEmpty();
        assertThat(bankReader.findPendingOperationsByAccount(EXISTING)).isEmpty();
        BudgetDataDto exported = snapshotService.export();
        assertThat(transactionAccountIds(exported)).containsEntry("tx_1", null);
        assertThat(pendingOperationAccountIds(exported)).containsEntry("op_1", null);
    }

    @Test
    @DisplayName("import : JSON antérieur à CPT-21A sur une base sans compte, aucun compte créé")
    void importLegacyJsonOnDatabaseWithoutAccount() throws Exception {
        ObjectNode legacy = budgetJson(null);
        ((ObjectNode) legacy.get("bankImport")).remove("accounts");

        importJson(legacy);

        assertThat(accountRepository.count()).isZero();
        BudgetDataDto exported = snapshotService.export();
        assertThat(exported.getBankImport().getAccounts()).isEmpty();
        assertThat(transactionAccountIds(exported)).containsEntry("tx_1", null).hasSize(1);
        assertThat(pendingOperationAccountIds(exported)).containsEntry("op_1", null).hasSize(1);
    }

    @Test
    @DisplayName("export -> import -> export est stable avec des comptes et des rattachements")
    void exportImportRoundTripWithAccountsIsStable() {
        createAccount(EXISTING, "Compte principal");
        createAccount(OTHER, "Compte joint");
        seedBankData();
        BudgetDataDto exported = snapshotService.export();

        snapshotService.importSnapshot(exported);
        assertSameSnapshot(snapshotService.export(), exported);

        // Les lignes déjà en base conservent leur compte à la réécriture : on les supprime pour
        // vérifier que le JSON seul suffit à reconstituer les rattachements.
        snapshotService.reset();
        assertThat(bankReader.findTransactionsByAccount(EXISTING)).isEmpty();

        snapshotService.importSnapshot(exported);
        assertSameSnapshot(snapshotService.export(), exported);
    }

    // ---------------------------------------------------------------------------------------------
    // Jeux de données et lectures
    // ---------------------------------------------------------------------------------------------

    private void createAccount(String id, String label) {
        accountRepository.save(new AccountEntity(id, label, Account.STATUS_ACTIF, null, null, null, null));
    }

    /** Trois transactions (deux sur le compte existant, une sans compte) et une opération en attente. */
    private void seedBankData() {
        BankImportModel model = new BankImportModel(null, List.of(), List.of(),
                List.of(transaction("tx_1"), transaction("tx_2"), transaction("tx_3")),
                List.of(new BankImportModel.PendingOperationModel("op_1", "2026-01-20", "2026-01-25", "cb", "",
                        "Opération en attente", new BigDecimal("-15.00"), "", "pending", null, null, "")),
                new ArrayList<>());
        transactionRunner.inTransaction(() -> {
            bankSnapshotWriter.replace(model);
            bankWriter.assignAccountToTransactions(List.of("tx_1", "tx_2"), EXISTING);
            bankWriter.assignAccountToPendingOperations(List.of("op_1"), EXISTING);
            return null;
        });
    }

    private static BankImportModel.BankTransactionModel transaction(String id) {
        return new BankImportModel.BankTransactionModel(id, "2026-01-15", "Libellé " + id,
                new BigDecimal("-42.50"));
    }

    /** Budget courant en JSON, avec une transaction et une opération désignant {@code accountId}. */
    private ObjectNode budgetJson(String accountId) {
        ObjectNode root = objectMapper.valueToTree(snapshotService.export());
        ObjectNode bankImport = (ObjectNode) root.get("bankImport");

        ObjectNode transaction = bankImport.putArray("transactions").addObject()
                .put("id", "tx_1")
                .put("date", "2026-01-15")
                .put("label", "Libellé tx_1")
                .put("amount", new BigDecimal("-42.50"))
                .put("categoryId", "");
        ArrayNode pendingOperations = bankImport.putArray("pendingOperations");
        ObjectNode pendingOperation = pendingOperations.addObject()
                .put("id", "op_1")
                .put("date", "2026-01-20")
                .put("label", "Opération en attente")
                .put("amount", new BigDecimal("-15.00"))
                .put("status", "pending");
        if (accountId != null) {
            transaction.put("accountId", accountId);
            pendingOperation.put("accountId", accountId);
        }
        return root;
    }

    private void importJson(ObjectNode body) throws Exception {
        mockMvc.perform(post("/api/v1/budget/import").contextPath("/api/v1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsBytes(body)))
                .andExpect(status().isOk());
    }

    /** {@code HashMap} remplie à la main : {@code accountId} peut être {@code null}. */
    private static Map<String, String> transactionAccountIds(BudgetDataDto dto) {
        Map<String, String> result = new HashMap<>();
        for (BankTransactionDto transaction : dto.getBankImport().getTransactions()) {
            result.put(transaction.getId(), transaction.getAccountId());
        }
        return result;
    }

    private static Map<String, String> pendingOperationAccountIds(BudgetDataDto dto) {
        Map<String, String> result = new HashMap<>();
        for (PendingOperationDto operation : dto.getBankImport().getPendingOperations()) {
            result.put(operation.getId(), operation.getAccountId());
        }
        return result;
    }

    /** L'ordre des lignes relues en base n'est pas garanti : seul le contenu est comparé. */
    private static void assertSameSnapshot(BudgetDataDto actual, BudgetDataDto expected) {
        assertThat(actual)
                .usingRecursiveComparison()
                .ignoringCollectionOrder()
                .withComparatorForType(Comparator.nullsFirst(BigDecimal::compareTo), BigDecimal.class)
                .isEqualTo(expected);
    }
}
