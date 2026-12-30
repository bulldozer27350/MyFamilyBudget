package com.moe.myfamilybudget.infra.jpa.workspace;

import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.PrePersist;
import java.util.UUID;

/**
 * Classe de base optionnelle pour les entités privées isolées par Workspace (DATA-001, DATA-004).
 *
 * <p>Renseigne automatiquement {@code workspace_id} à la persistance depuis
 * {@link WorkspaceContext#requireCurrentWorkspaceId()} s'il n'a pas été affecté explicitement.</p>
 */
@MappedSuperclass
public abstract class WorkspaceScopedEntity {

    @Column(name = "workspace_id", nullable = false, updatable = false)
    private UUID workspaceId;

    @PrePersist
    void assignWorkspaceIfAbsent() {
        if (this.workspaceId == null) {
            this.workspaceId = WorkspaceContext.requireCurrentWorkspaceId();
        }
    }

    public UUID getWorkspaceId() {
        return workspaceId;
    }

    public void setWorkspaceId(UUID workspaceId) {
        this.workspaceId = workspaceId;
    }
}
