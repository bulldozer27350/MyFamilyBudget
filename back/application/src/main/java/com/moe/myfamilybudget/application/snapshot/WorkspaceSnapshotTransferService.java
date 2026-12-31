package com.moe.myfamilybudget.application.snapshot;

import org.springframework.stereotype.Service;

import com.moe.myfamilybudget.api.model.BudgetDataDto;

/**
 * Service d'export/import versionné d'un Workspace complet (MIG-001, MIG-002).
 *
 * <p>À l'import :
 * <ol>
 *   <li>exige une confirmation explicite ({@code confirmReplace == true}) car les données actuelles du
 *       Workspace cible seront remplacées atomiquement ;</li>
 *   <li>valide la structure, la version de schéma et la cohérence des références internes (fail-fast) ;</li>
 *   <li>réalloue tous les identifiants locaux du document vers de nouveaux identifiants cibles ;</li>
 *   <li>délègue le remplacement atomique à {@link GlobalBudgetSnapshotService#importSnapshot(BudgetDataDto)}.</li>
 * </ol>
 * </p>
 */
@Service
public class WorkspaceSnapshotTransferService {

    public static final String REPLACE_WARNING_MESSAGE =
            "Attention : l'import remplace l'intégralité des données actuelles de ce Workspace. "
                    + "Les données existantes non sauvegardées seront perdues. Confirmez explicitement "
                    + "avec confirmReplace=true après avoir effectué une sauvegarde.";

    private final GlobalBudgetSnapshotService snapshotService;

    public WorkspaceSnapshotTransferService(GlobalBudgetSnapshotService snapshotService) {
        this.snapshotService = snapshotService;
    }

    public WorkspaceSnapshotEnvelope exportEnvelope(String sourceMode) {
        return WorkspaceSnapshotEnvelope.of(sourceMode, snapshotService.export());
    }

    public BudgetDataDto importEnvelope(WorkspaceSnapshotEnvelope envelope, boolean confirmReplace) {
        requireConfirmation(confirmReplace);
        WorkspaceSnapshotValidator.validateEnvelope(envelope);
        BudgetDataDto data = envelope.data();
        WorkspaceSnapshotIdRemapper.remapInPlace(data);
        return snapshotService.importSnapshotRestoringAccounts(data);
    }

    public BudgetDataDto importLegacyPayload(BudgetDataDto legacyBody, boolean confirmReplace) {
        requireConfirmation(confirmReplace);
        WorkspaceSnapshotValidator.validateReferences(legacyBody);
        WorkspaceSnapshotIdRemapper.remapInPlace(legacyBody);
        return snapshotService.importSnapshot(legacyBody);
    }

    private static void requireConfirmation(boolean confirmReplace) {
        if (!confirmReplace) {
            throw new IllegalArgumentException(REPLACE_WARNING_MESSAGE);
        }
    }
}
