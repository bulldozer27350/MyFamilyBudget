package com.moe.myfamilybudget.application.command;

import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;

import org.springframework.stereotype.Service;

import com.moe.myfamilybudget.application.port.MutationSilo;
import com.moe.myfamilybudget.application.port.SiloMutationLock;
import com.moe.myfamilybudget.application.port.TransactionRunner;
import com.moe.myfamilybudget.domain.bankpointage.model.BankImportModel;
import com.moe.myfamilybudget.domain.bankpointage.port.BankImportChange;
import com.moe.myfamilybudget.domain.bankpointage.port.BankImportModifier;
import com.moe.myfamilybudget.domain.bankpointage.port.BankReader;
import com.moe.myfamilybudget.domain.bankpointage.port.BankWriter;

/**
 * Service de commande du domaine Import Bancaire / Rapprochement (RF-A00, DB-040).
 * Unique point d'ecriture des transactions bancaires et rapprochements : valide la commande puis delegue
 * au port {@link BankWriter}. N'a plus de dependance directe vers {@code PersistenceManager}.
 *
 * <p>SILO-213 (lot B) : l'import bancaire s'ecrit directement dans ses tables ({@code JpaBankStore}, etape 3/5
 * de la migration relationnelle depuis le document JSON unique -- voir
 * areas/bank-pointage-relational-migration.md cote projet), sans passer
 * par le modele global. L'ecriture n'a donc plus d'autre garantie de serialisation et d'atomicite que celles
 * prises ici : elle s'execute dans une transaction du {@link TransactionRunner}, apres la prise du verrou du
 * silo Banque/Pointage ({@link SiloMutationLock}). La synchronisation Enable Banking ecrit par ce meme service
 * (cablage du composition root), donc avec les memes garanties.
 *
 * <p>Lecture-modification-ecriture : {@link #modifyBankImport} lit l'import <em>sous le verrou</em>, dans la
 * meme transaction que l'ecriture. Lire l'import hors verrou puis le reecrire en entier perdait la modification
 * d'une ecriture concurrente (synchronisation Enable Banking contre action de l'utilisateur, deux modifications
 * de transactions distinctes) : toute ecriture de l'import passe par cette methode (etape b3 de la decision du
 * plan 21). Implemente {@link BankImportModifier} pour la synchronisation Enable Banking, qui ne depend pas de
 * l'application.
 */
@Service
public class BankImportCommandService implements BankImportModifier {

    /** Silo ecrit par la mise a jour de l'import bancaire. */
    private static final Set<MutationSilo> UPDATE_SILOS = EnumSet.of(MutationSilo.BANK_POINTAGE);

    private final BankReader bankReader;
    private final BankWriter bankWriter;
    private final SiloMutationLock siloMutationLock;
    private final TransactionRunner transactionRunner;

    public BankImportCommandService(BankReader bankReader,
                                    BankWriter bankWriter,
                                    SiloMutationLock siloMutationLock,
                                    TransactionRunner transactionRunner) {
        this.bankReader = bankReader;
        this.bankWriter = bankWriter;
        this.siloMutationLock = siloMutationLock;
        this.transactionRunner = transactionRunner;
    }

    /**
     * Modifie l'import bancaire sans perte de modification concurrente : dans une transaction, apres la prise du
     * verrou du silo Banque/Pointage, l'import courant est lu, {@code modification} calcule le resultat, puis
     * l'import qu'elle renvoie est ecrit (aucune ecriture si {@link BankImportChange#updatedImport()} est
     * {@code null}). Une exception de {@code modification} (refus, introuvable) annule la transaction et est
     * propagee telle quelle ; rien n'est ecrit.
     *
     * <p>{@code modification} s'execute sous verrou : elle doit rester un calcul sur l'import recu, sans appel
     * long ni lecture d'un autre silo.
     *
     * @return la valeur {@link BankImportChange#result()} de la modification
     */
    @Override
    public <T> T modifyBankImport(Function<BankImportModel, BankImportChange<T>> modification) {
        Objects.requireNonNull(modification, "La modification de l'import bancaire est obligatoire");
        return transactionRunner.inTransaction(() -> {
            siloMutationLock.lockForCurrentTransaction(UPDATE_SILOS);
            BankImportChange<T> change = modification.apply(bankReader.getBankImport());
            if (change == null) {
                throw new IllegalStateException("La modification de l'import bancaire n'a renvoye aucun resultat");
            }
            if (change.updatedImport() != null) {
                bankWriter.updateBankImport(change.updatedImport());
            }
            return change.result();
        });
    }

    /**
     * Remplace les rapprochements (matchings) d'un seul mois (perf-pointage-01) : contrairement a
     * {@link #modifyBankImport}, ne lit pas l'import courant -- {@code links} est deja la liste complete
     * des liens voulue pour ce mois (contrat de l'ecran de pointage), aucune autre donnee du silo n'est
     * necessaire pour l'ecrire. Toujours sous verrou et dans une transaction, comme {@link #modifyBankImport} :
     * {@link BankWriter#replaceMatchingForMonth} ne reecrit que les 3 tables de rapprochement du mois
     * concerne, jamais les 7 autres tables du silo (transactions, categories, regles, operations en cours).
     *
     * @param monthISO mois concerne, au format {@code AAAA-MM}
     * @param links    liens de rapprochement complets pour ce mois (remplace l'existant pour ce seul mois)
     */
    public void replaceMatchingForMonth(String monthISO, List<BankImportModel.MatchingLinkModel> links) {
        Objects.requireNonNull(monthISO, "Le mois (AAAA-MM) est obligatoire pour enregistrer un pointage");
        transactionRunner.inTransaction(() -> {
            siloMutationLock.lockForCurrentTransaction(UPDATE_SILOS);
            bankWriter.replaceMatchingForMonth(monthISO, links);
            return null;
        });
    }

    /**
     * CPT-07 (back/doc/architecture/35-backlog-comptes-courants-multiples.md) : rattache les transactions
     * designees au compte courant {@code accountId} (typiquement les transactions nouvellement creees par
     * un import qui vient d'avoir lieu, manuel ou Enable Banking). Comme {@link #replaceMatchingForMonth},
     * sous verrou et dans une transaction, mais sans lire l'import courant au prealable : delegue
     * directement a {@link BankWriter#assignAccountToTransactions}.
     *
     * <p>Surcharge la methode par defaut de {@link BankImportModifier} : seule implementation du port dans
     * ce module, utilisee aussi bien par {@code DefaultBankPointageUseCase} (import manuel) que par la
     * synchronisation Enable Banking (cablage du composition root, {@code DomainEngineConfig}).
     */
    @Override
    public void assignAccountToTransactions(List<String> transactionIds, String accountId) {
        if (transactionIds == null || transactionIds.isEmpty()) {
            return;
        }
        transactionRunner.inTransaction(() -> {
            siloMutationLock.lockForCurrentTransaction(UPDATE_SILOS);
            bankWriter.assignAccountToTransactions(transactionIds, accountId);
            return null;
        });
    }

    /**
     * CPT-11C (back/doc/architecture/35-backlog-comptes-courants-multiples.md, section 3.5) : rattache
     * les operations en attente designees au compte courant {@code accountId} (action « Changer de compte
     * cible »). Meme gabarit que {@link #assignAccountToTransactions} (CPT-07), mais pas d'exposition sur
     * {@link BankImportModifier} : contrairement a la synchronisation Enable Banking pour les transactions,
     * aucun appelant hors application n'a besoin de reaffecter une operation en attente sans dependre de
     * ce module.
     */
    public void assignAccountToPendingOperations(List<String> pendingOperationIds, String accountId) {
        if (pendingOperationIds == null || pendingOperationIds.isEmpty()) {
            return;
        }
        transactionRunner.inTransaction(() -> {
            siloMutationLock.lockForCurrentTransaction(UPDATE_SILOS);
            bankWriter.assignAccountToPendingOperations(pendingOperationIds, accountId);
            return null;
        });
    }

    /**
     * CPT-INC-01 : surcharge manquante jusqu'ici, alors que {@code DefaultEnableBankingSyncService}
     * (dépôt myfamilybudget-domain-bank-pointage) appelle déjà {@link BankImportModifier#findTransactionsByAccount}
     * dès qu'un compte Enable Banking est rapproché d'un compte interne (par libellé, CPT-06, ou par
     * association explicite depuis l'écran « Connexion bancaire », CPT-07) — voir le javadoc de
     * {@link BankImportModifier#findTransactionsByAccount}, qui décrivait déjà cette délégation sans qu'elle
     * soit implémentée. Sans cette surcharge, la méthode par défaut du port lève une
     * {@link UnsupportedOperationException} dès qu'un compte est rapproché, avant même l'appel à
     * {@link #modifyBankImport} : la synchronisation échoue alors pour ce compte et les transactions
     * récupérées ne sont jamais importées ni rattachées, et restent seulement visibles (sans compte) dans
     * l'onglet « Tous les comptes » de la vue Import si un import antérieur, non rapproché, avait déjà eu
     * lieu. Lecture seule, sans verrou (même raisonnement que les autres appels directs à
     * {@link BankReader#findTransactionsByAccount} dans ce module, par ex. {@code DefaultBankPointageUseCase}).
     */
    @Override
    public List<BankImportModel.BankTransactionModel> findTransactionsByAccount(String accountId) {
        return bankReader.findTransactionsByAccount(accountId);
    }
}
