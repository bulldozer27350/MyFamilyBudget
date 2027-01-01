package com.moe.myfamilybudget.application.snapshot;

import org.springframework.stereotype.Service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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
    private final ObjectMapper objectMapper;

    public WorkspaceSnapshotTransferService(GlobalBudgetSnapshotService snapshotService, ObjectMapper objectMapper) {
        this.snapshotService = snapshotService;
        this.objectMapper = objectMapper;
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

    /**
     * Point d'entrée unique de {@code POST /workspaces/snapshot/import}, tolérant aux deux formats
     * de fichier qu'un utilisateur peut légitimement présenter (MIG-003) :
     * <ul>
     *   <li>l'enveloppe versionnée {@link WorkspaceSnapshotEnvelope} ({@code schemaVersion}/
     *       {@code exportedAt}/{@code sourceMode}/{@code data}), produite par
     *       {@code GET /workspaces/snapshot/export} ;</li>
     *   <li>un export {@link BudgetDataDto} brut, non enveloppé, tel que produit historiquement par
     *       {@code GET /budget} (SILO-319) et déjà détenu par des utilisateurs existants.</li>
     * </ul>
     * La présence du champ {@code schemaVersion} détermine le format : ce champ n'existe dans
     * aucune des propriétés de {@link BudgetDataDto}, sa présence désigne donc sans ambiguïté
     * l'enveloppe versionnée.
     *
     * @param body corps de la requête, encore non typé à ce stade
     * @param confirmReplace confirmation explicite du remplacement (voir {@link #REPLACE_WARNING_MESSAGE})
     */
    public BudgetDataDto importAny(JsonNode body, boolean confirmReplace) {
        if (body != null && body.hasNonNull("schemaVersion")) {
            WorkspaceSnapshotEnvelope envelope = objectMapper.convertValue(body, WorkspaceSnapshotEnvelope.class);
            return importEnvelope(envelope, confirmReplace);
        }
        BudgetDataDto legacyBody = body == null ? null : objectMapper.convertValue(body, BudgetDataDto.class);
        return importLegacyPayload(legacyBody, confirmReplace);
    }

    private static void requireConfirmation(boolean confirmReplace) {
        if (!confirmReplace) {
            throw new IllegalArgumentException(REPLACE_WARNING_MESSAGE);
        }
    }
}
