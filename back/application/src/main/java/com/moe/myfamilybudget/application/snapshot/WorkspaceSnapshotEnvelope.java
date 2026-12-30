package com.moe.myfamilybudget.application.snapshot;

import java.time.Instant;
import java.util.Objects;

import com.moe.myfamilybudget.api.model.BudgetDataDto;

/**
 * Enveloppe JSON versionnée pour l'export et l'import d'un Workspace complet (MIG-001, MIG-002).
 *
 * <p>Ne contient ni secret d'authentification, ni session, ni {@code workspace_id} réutilisable :
 * le Workspace cible est toujours imposé par le contexte authentifié à l'import.</p>
 */
public record WorkspaceSnapshotEnvelope(
        String schemaVersion,
        Instant exportedAt,
        String sourceMode,
        BudgetDataDto data) {

    public static final String CURRENT_SCHEMA_VERSION = "1.0";

    public static WorkspaceSnapshotEnvelope of(String sourceMode, BudgetDataDto data) {
        return new WorkspaceSnapshotEnvelope(
                CURRENT_SCHEMA_VERSION,
                Instant.now(),
                Objects.requireNonNull(sourceMode, "sourceMode est obligatoire"),
                Objects.requireNonNull(data, "data est obligatoire"));
    }
}
