package com.moe.myfamilybudget.server.internal.calculation;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.transaction.annotation.Transactional;

import com.moe.myfamilybudget.application.port.TransactionRunner;
import com.moe.myfamilybudget.domain.bankpointage.core.persistence.BankCategoryRepository;
import com.moe.myfamilybudget.domain.bankpointage.core.persistence.BankMatchingLinkRepository;
import com.moe.myfamilybudget.domain.bankpointage.core.persistence.BankMatchingLinkTxRepository;
import com.moe.myfamilybudget.domain.bankpointage.core.persistence.BankMatchingRepository;
import com.moe.myfamilybudget.domain.bankpointage.core.persistence.BankTransactionEntity;
import com.moe.myfamilybudget.domain.bankpointage.core.persistence.BankTransactionRepository;
import com.moe.myfamilybudget.domain.bankpointage.core.persistence.BankTransactionSplitRepository;
import com.moe.myfamilybudget.domain.bankpointage.core.persistence.JpaBankStore;
import com.moe.myfamilybudget.domain.bankpointage.model.BankImportModel;
import com.moe.myfamilybudget.domain.bankpointage.model.BankImportMutatedEvent;
import com.moe.myfamilybudget.domain.bankpointage.model.BankTransactionPage;

/**
 * Étape 3/5 de la migration relationnelle de l'import bancaire (areas/bank-pointage-relational-migration.md,
 * côté projet) : {@link JpaBankStore} sur le schéma relationnel (tables {@code bank_transaction},
 * {@code bank_category}, etc., étape 1/5), et non plus le document JSON unique {@code bank_import_document}.
 *
 * <p>Remplace l'ancien test du même nom (un {@link JpaBankStore} adossé à un faux
 * {@code BankImportDocumentRepository} en mémoire) : le nouveau constructeur dépend de dix repositories JPA
 * réels, ce qu'une simple doublure en mémoire ne peut plus représenter fidèlement (contraintes de clé
 * étrangère entre tables, identifiants générés pour les liens de rapprochement). Utilise donc une vraie base
 * H2, comme {@code PersistenceAdaptersJpaRoundTripTest} pour les autres silos.
 */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:jpabankstoretest;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE;NON_KEYWORDS=MONTH")
@RecordApplicationEvents
@Transactional
@DisplayName("Étape 3 -- JpaBankStore (schéma relationnel)")
class JpaBankStoreTest {

    private static final BankImportModel.BankTransactionSplitModel TX_SPLIT =
            new BankImportModel.BankTransactionSplitModel("split_1", "cat_courses", new BigDecimal("30"), "Part courses");

    private static final BankImportModel BANK_IMPORT = new BankImportModel(
            List.of(
                    new BankImportModel.BankTransactionModel("tx_1", "2026-05-05", "Paiement Loyer", "VIR",
                            new BigDecimal("-800"), "cat_loyer", List.of()),
                    new BankImportModel.BankTransactionModel("tx_2", "2026-05-06", "Supermarche", "CB",
                            new BigDecimal("-80"), null, List.of(TX_SPLIT))),
            List.of(
                    new BankImportModel.CategoryModel("cat_loyer", "Logement", "Depense", "Non"),
                    new BankImportModel.CategoryModel("cat_courses", "Courses", "Depense", "Oui")),
            List.of(
                    new BankImportModel.MatchingModel("2026-05", List.of(
                            new BankImportModel.MatchingLinkModel("ligne_loyer", List.of("tx_1"))))));

    @Autowired
    private ApplicationContext context;

    @Autowired
    private ApplicationEvents events;

    @BeforeEach
    void startFromBlankDatabase() {
        bankStore().reset();
    }

    private long mutatedEventCount() {
        return events.stream(BankImportMutatedEvent.class).count();
    }

    @Test
    @DisplayName("sans donnees : un import vide (jamais null) est restitue")
    void emptyImportByDefault() {
        BankImportModel bank = bankStore().getBankImport();

        assertThat(bank).isNotNull();
        assertThat(bank.transactions()).isEmpty();
        assertThat(bank.categories()).isEmpty();
        assertThat(bank.matchings()).isEmpty();
    }

    @Test
    @DisplayName("updateBankImport : l'import est relu a l'identique (transactions, categories, repartition, rapprochement), un evenement")
    void updateIsReadBack() {
        bankStore().updateBankImport(BANK_IMPORT);

        BankImportModel reread = bankStore().getBankImport();
        assertThat(reread.transactions()).extracting(BankImportModel.BankTransactionModel::id)
                .containsExactlyInAnyOrder("tx_1", "tx_2");
        assertThat(reread.categories()).extracting(BankImportModel.CategoryModel::id)
                .containsExactlyInAnyOrder("cat_loyer", "cat_courses");
        assertThat(reread.transactions()).filteredOn(tx -> tx.id().equals("tx_2"))
                .singleElement()
                .satisfies(tx -> {
                    assertThat(tx.categoryId()).isEmpty(); // null cote modele -> "" (jamais null)
                    assertThat(tx.splits()).extracting(BankImportModel.BankTransactionSplitModel::id)
                            .containsExactly("split_1");
                });
        assertThat(reread.matchings()).singleElement().satisfies(m -> {
            assertThat(m.month()).isEqualTo("2026-05");
            assertThat(m.links()).singleElement().satisfies(link -> {
                assertThat(link.budgetLineId()).isEqualTo("ligne_loyer");
                assertThat(link.txIds()).containsExactly("tx_1");
            });
        });

        assertThat(transactionRepository().count()).isEqualTo(2);
        assertThat(categoryRepository().count()).isEqualTo(2);
        assertThat(transactionSplitRepository().count()).isEqualTo(1);
        assertThat(matchingRepository().count()).isEqualTo(1);
        assertThat(matchingLinkRepository().count()).isEqualTo(1);
        assertThat(matchingLinkTxRepository().count()).isEqualTo(1);
    }

    @Test
    @DisplayName("updateBankImport remplace integralement l'import precedent (aucune ligne residuelle dans aucune table)")
    void updateReplacesPreviousImport() {
        bankStore().updateBankImport(BANK_IMPORT);

        bankStore().updateBankImport(new BankImportModel(List.of(), List.of(), List.of()));

        assertThat(bankStore().getBankImport().transactions()).isEmpty();
        assertThat(transactionRepository().count()).isZero();
        assertThat(categoryRepository().count()).isZero();
        assertThat(transactionSplitRepository().count()).isZero();
        assertThat(matchingRepository().count()).isZero();
        assertThat(matchingLinkRepository().count()).isZero();
        assertThat(matchingLinkTxRepository().count()).isZero();
    }

    @Test
    @DisplayName("updateBankImport(null) est ignore : import conserve, aucun evenement supplementaire")
    void updateNullIsIgnored() {
        bankStore().updateBankImport(BANK_IMPORT);
        long eventsBefore = mutatedEventCount();

        bankStore().updateBankImport(null);

        assertThat(bankStore().getBankImport().transactions()).hasSize(2);
        assertThat(mutatedEventCount()).isEqualTo(eventsBefore);
    }

    @Test
    @DisplayName("replace(null) : toutes les tables sont videes, import vide restitue")
    void replaceNullClearsAllTables() {
        bankStore().replace(BANK_IMPORT);

        bankStore().replace(null);

        assertThat(transactionRepository().count()).isZero();
        assertThat(categoryRepository().count()).isZero();
        assertThat(bankStore().getBankImport().transactions()).isEmpty();
    }

    @Test
    @DisplayName("reset : toutes les tables sont videes et un evenement est publie")
    void resetClearsAllTablesAndPublishesEvent() {
        bankStore().replace(BANK_IMPORT);
        long eventsBefore = mutatedEventCount();

        bankStore().reset();

        assertThat(transactionRepository().count()).isZero();
        assertThat(bankStore().getBankImport().transactions()).isEmpty();
        assertThat(mutatedEventCount()).isGreaterThan(eventsBefore);
    }

    @Test
    @DisplayName("étape 4 -- findTransactions filtre par categorisation, pagine et inclut les repartitions")
    void findTransactionsFiltersAndPaginatesWithSplits() {
        bankStore().updateBankImport(BANK_IMPORT);

        BankTransactionPage uncategorized = bankStore().findTransactions(false, null, null, null, null,
            null, null, 0, 10);
        assertThat(uncategorized.transactions()).extracting(BankImportModel.BankTransactionModel::id)
                .containsExactly("tx_2");
        assertThat(uncategorized.transactions().get(0).splits())
                .extracting(BankImportModel.BankTransactionSplitModel::id)
                .containsExactly("split_1");
        assertThat(uncategorized.totalElements()).isEqualTo(1);

        BankTransactionPage categorized = bankStore().findTransactions(true, null, null, null, null, null, null, 0, 10);
        assertThat(categorized.transactions()).extracting(BankImportModel.BankTransactionModel::id)
                .containsExactly("tx_1");

        BankTransactionPage firstOfOne = bankStore().findTransactions(null, null, null, null, null, null, null, 0, 1);
        assertThat(firstOfOne.transactions()).hasSize(1);
        assertThat(firstOfOne.totalElements()).isEqualTo(2);
        assertThat(firstOfOne.totalPages()).isEqualTo(2);
    }

    @Test
    @DisplayName("CPT-04B -- findTransactions filtre par compte, et account_id survit à une réécriture complète")
    void findTransactionsFiltersByAccountAndAccountIdSurvivesRewrite() {
        bankStore().updateBankImport(BANK_IMPORT);

        // account_id n'existe pas dans BankImportModel : affecté directement en base, comme le ferait
        // le backfill CPT-02 ou une future affectation manuelle (hors périmètre de ce patch).
        // Exécuté dans une transaction : BankTransactionEntity est un Persistable avec isNew() == true,
        // donc save() sur une entité détachée déclencherait un INSERT au lieu d'un UPDATE.
        context.getBean(TransactionRunner.class).inTransaction(() -> {
            BankTransactionEntity tx1 = transactionRepository().findById("tx_1").orElseThrow();
            tx1.setAccountId("compte-a");
            transactionRepository().save(tx1);
            return null;
        });
        // tx_2 reste sans compte (account_id NULL), comme une transaction important antérieure à CPT-02.

        BankTransactionPage onlyCompteA = bankStore().findTransactions(null, null, null, null, null, null, null, 0,
                10, "compte-a");
        assertThat(onlyCompteA.transactions()).extracting(BankImportModel.BankTransactionModel::id)
                .containsExactly("tx_1");

        BankTransactionPage everyAccount = bankStore().findTransactions(null, null, null, null, null, null, null, 0,
                10, null);
        assertThat(everyAccount.transactions()).extracting(BankImportModel.BankTransactionModel::id)
                .containsExactlyInAnyOrder("tx_1", "tx_2");

        // Catégoriser tx_1 (ou toute autre mutation du domaine) passe par updateBankImport, donc par rewrite() :
        // sans la préservation ajoutée en CPT-04B, account_id serait silencieusement reperdu ici.
        bankStore().updateBankImport(BANK_IMPORT);

        BankTransactionPage stillOnlyCompteA = bankStore().findTransactions(null, null, null, null, null, null, null,
                0, 10, "compte-a");
        assertThat(stillOnlyCompteA.transactions()).extracting(BankImportModel.BankTransactionModel::id)
                .containsExactly("tx_1");
    }

    @Test
    @DisplayName("étape 4 -- la recherche par libellé est appliquée par la requête, avant la pagination")
    void findTransactionsSearchIsAppliedBeforePagination() {
        BankImportModel threeTransactions = new BankImportModel(
                List.of(
                        new BankImportModel.BankTransactionModel("tx_1", "2026-05-01", "Virement Loyer", "",
                                new BigDecimal("-800"), "cat_loyer", List.of()),
                        new BankImportModel.BankTransactionModel("tx_2", "2026-05-02", "Supermarché Leclerc", "",
                                new BigDecimal("-80"), null, List.of()),
                        new BankImportModel.BankTransactionModel("tx_3", "2026-05-03", "Virement Salaire", "",
                                new BigDecimal("1500"), "cat_salaire", List.of())),
                List.of(
                        new BankImportModel.CategoryModel("cat_loyer", "Logement", "Depense", "Non"),
                        new BankImportModel.CategoryModel("cat_salaire", "Revenu", "Revenu", "Non")),
                List.of());
        bankStore().updateBankImport(threeTransactions);

        // Taille de page de 1 : avant le correctif, "tx_1" et "tx_3" (qui matchent "virement") auraient été
        // réparties sur deux pages serveur distinctes, chacune ensuite filtrée après coup côté appelant —
        // exactement le bug reproduit ici : les deux résultats d'une même recherche doivent apparaître sur
        // les pages que cette méthode retourne elle-même, pas sur des pages distinctes d'un jeu non filtré.
        BankTransactionPage firstPage = bankStore().findTransactions(null, "virement", null, null, null,
            null, null, 0, 1);
        assertThat(firstPage.totalElements()).isEqualTo(2);
        assertThat(firstPage.totalPages()).isEqualTo(2);
        assertThat(firstPage.transactions()).extracting(BankImportModel.BankTransactionModel::id)
                .containsExactly("tx_3"); // tri par date desc : 03/05 avant 01/05

        BankTransactionPage secondPage = bankStore().findTransactions(null, "virement", null, null, null,
            null, null, 1, 1);
        assertThat(secondPage.transactions()).extracting(BankImportModel.BankTransactionModel::id)
                .containsExactly("tx_1");

        // La recherche se combine avec le filtre de categorisation existant.
        BankTransactionPage searchAndCategorized = bankStore().findTransactions(true, "virement", null, null, null,
            null, null, 0, 10);
        assertThat(searchAndCategorized.transactions()).extracting(BankImportModel.BankTransactionModel::id)
                .containsExactlyInAnyOrder("tx_1", "tx_3");

        // Insensible a la casse.
        BankTransactionPage caseInsensitive = bankStore().findTransactions(null, "LECLERC", null, null, null,
            null, null, 0, 10);
        assertThat(caseInsensitive.transactions()).extracting(BankImportModel.BankTransactionModel::id)
                .containsExactly("tx_2");

        // Recherche sans resultat : page vide, pas une erreur.
        BankTransactionPage noMatch = bankStore().findTransactions(null, "inexistant", null, null, null,
            null, null, 0, 10);
        assertThat(noMatch.transactions()).isEmpty();
        assertThat(noMatch.totalElements()).isZero();
    }

    @Test
    @DisplayName("étape 4 -- le filtre de date, de montant et de categorie sont appliqués par la requête, avant la pagination")
    void findTransactionsColumnFiltersAreAppliedBeforePagination() {
        BankImportModel.BankTransactionSplitModel splitCourses = new BankImportModel.BankTransactionSplitModel(
                "split_1", "cat_courses", new BigDecimal("30"), "Part courses");
        BankImportModel threeTransactions = new BankImportModel(
                List.of(
                        new BankImportModel.BankTransactionModel("tx_1", "2026-03-15", "Loyer", "",
                                new BigDecimal("-800.00"), "cat_loyer", List.of()),
                        new BankImportModel.BankTransactionModel("tx_2", "2026-04-15", "Supermarche", "",
                                new BigDecimal("-80.00"), null, List.of(splitCourses)),
                        new BankImportModel.BankTransactionModel("tx_3", "2026-05-20", "Salaire", "",
                                new BigDecimal("1500.00"), "cat_salaire", List.of())),
                List.of(
                        new BankImportModel.CategoryModel("cat_loyer", "Logement", "Depense", "Non"),
                        new BankImportModel.CategoryModel("cat_courses", "Courses", "Depense", "Oui"),
                        new BankImportModel.CategoryModel("cat_salaire", "Revenu", "Revenu", "Non")),
                List.of());
        bankStore().updateBankImport(threeTransactions);

        // Filtre date (format affiche JJ/MM/AAAA, sous-chaine) : page de taille 1 pour verifier qu'un filtre
        // sur une colonne autre que le libelle est bien applique avant la pagination (et pas seulement sur la
        // page courante).
        BankTransactionPage byDate = bankStore().findTransactions(null, null, "15/0", null, null, null, null, 0, 1);
        assertThat(byDate.totalElements()).isEqualTo(2); // tx_1 (15/03) et tx_2 (15/04)
        assertThat(byDate.totalPages()).isEqualTo(2);

        // Filtre montant : correspond a la representation decimale brute (sous-chaine sur les chiffres
        // significatifs, insensible a un eventuel formatage different des decimales selon la base).
        BankTransactionPage byAmount = bankStore().findTransactions(null, null, null, "800", null, null, null, 0, 10);
        assertThat(byAmount.transactions()).extracting(BankImportModel.BankTransactionModel::id)
                .containsExactly("tx_1");

        // Filtre categorie : un identifiant de categorie correspond aussi a une transaction ventilee portant
        // cette categorie dans l'une de ses parts (tx_2, non categorisee elle-meme mais ventilee sur
        // cat_courses).
        BankTransactionPage byCategory = bankStore().findTransactions(null, null, null, null, "cat_courses",
            null, null, 0, 10);
        assertThat(byCategory.transactions()).extracting(BankImportModel.BankTransactionModel::id)
                .containsExactly("tx_2");

        // Jeton reserve "__split__" : toute transaction ventilee, quelle que soit la categorie des parts.
        BankTransactionPage split = bankStore().findTransactions(null, null, null, null, "__split__",
            null, null, 0, 10);
        assertThat(split.transactions()).extracting(BankImportModel.BankTransactionModel::id)
                .containsExactly("tx_2");

        // Jeton reserve "__none__" : ni categorie directe, ni ventilation.
        BankTransactionPage none = bankStore().findTransactions(null, null, null, null, "__none__", null, null, 0, 10);
        assertThat(none.transactions()).isEmpty();
    }

    @Test
    @DisplayName("étape 4 -- le tri (sortBy/sortDir) est appliqué par la requête, avant la pagination")
    void findTransactionsSortIsAppliedBeforePagination() {
        BankImportModel threeTransactions = new BankImportModel(
                List.of(
                        // Montant croissant (-80, 100, 1500) dans un ordre de date qui n'est pas celui du montant,
                        // pour s'assurer que le tri par montant ne retombe pas accidentellement sur le tri par date.
                        new BankImportModel.BankTransactionModel("tx_1", "2026-05-20", "Salaire", "",
                                new BigDecimal("1500.00"), "cat_salaire", List.of()),
                        new BankImportModel.BankTransactionModel("tx_2", "2026-03-15", "Loyer", "",
                                new BigDecimal("-80.00"), "cat_loyer", List.of()),
                        new BankImportModel.BankTransactionModel("tx_3", "2026-04-10", "Remboursement", "",
                                new BigDecimal("100.00"), "cat_courses", List.of())),
                List.of(
                        new BankImportModel.CategoryModel("cat_loyer", "Logement", "Depense", "Non"),
                        new BankImportModel.CategoryModel("cat_courses", "Courses", "Depense", "Oui"),
                        new BankImportModel.CategoryModel("cat_salaire", "Revenu", "Revenu", "Non")),
                List.of());
        bankStore().updateBankImport(threeTransactions);

        // Tri par montant croissant, page de taille 1 : le montant le plus bas doit être sur la première
        // page, et le plus haut sur la dernière, quelle que soit la date — un tri qui ne porterait que sur
        // la page déjà renvoyée donnerait un ordre incohérent d'une page à l'autre.
        BankTransactionPage ascFirstPage = bankStore().findTransactions(null, null, null, null, null,
                "amount", "asc", 0, 1);
        assertThat(ascFirstPage.transactions()).extracting(BankImportModel.BankTransactionModel::id)
                .containsExactly("tx_2"); // -80.00
        BankTransactionPage ascLastPage = bankStore().findTransactions(null, null, null, null, null,
                "amount", "asc", 2, 1);
        assertThat(ascLastPage.transactions()).extracting(BankImportModel.BankTransactionModel::id)
                .containsExactly("tx_1"); // 1500.00

        // Tri par montant décroissant : ordre inverse.
        BankTransactionPage desc = bankStore().findTransactions(null, null, null, null, null, "amount", "desc", 0, 10);
        assertThat(desc.transactions()).extracting(BankImportModel.BankTransactionModel::id)
                .containsExactly("tx_1", "tx_3", "tx_2");

        // Tri par libellé ascendant (insensible à la casse) : Loyer, Remboursement, Salaire.
        BankTransactionPage byLabel = bankStore().findTransactions(null, null, null, null, null, "label", "asc",
                0, 10);
        assertThat(byLabel.transactions()).extracting(BankImportModel.BankTransactionModel::id)
                .containsExactly("tx_2", "tx_3", "tx_1");

        // sortBy non reconnu (colonne Catégorie / Ventilation, volontairement non triable côté serveur) :
        // retombe sur le tri par défaut (date décroissante), sans erreur.
        BankTransactionPage byCategoryNotSortable = bankStore().findTransactions(null, null, null, null, null,
                "categoryId", "asc", 0, 10);
        assertThat(byCategoryNotSortable.transactions()).extracting(BankImportModel.BankTransactionModel::id)
                .containsExactly("tx_1", "tx_3", "tx_2"); // date décroissante : 20/05, 10/04, 15/03
    }

    private JpaBankStore bankStore() {
        return context.getBean(JpaBankStore.class);
    }

    private BankTransactionRepository transactionRepository() {
        return context.getBean(BankTransactionRepository.class);
    }

    private BankTransactionSplitRepository transactionSplitRepository() {
        return context.getBean(BankTransactionSplitRepository.class);
    }

    private BankCategoryRepository categoryRepository() {
        return context.getBean(BankCategoryRepository.class);
    }

    private BankMatchingRepository matchingRepository() {
        return context.getBean(BankMatchingRepository.class);
    }

    private BankMatchingLinkRepository matchingLinkRepository() {
        return context.getBean(BankMatchingLinkRepository.class);
    }

    private BankMatchingLinkTxRepository matchingLinkTxRepository() {
        return context.getBean(BankMatchingLinkTxRepository.class);
    }
}
