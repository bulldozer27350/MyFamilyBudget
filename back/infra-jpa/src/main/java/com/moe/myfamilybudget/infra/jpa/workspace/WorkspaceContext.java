package com.moe.myfamilybudget.infra.jpa.workspace;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;

/**
 * Contexte de thread portant le {@code workspace_id} courant pour l'isolation des données
 * (DATA-003).
 *
 * <p>Aucun fallback silencieux n'est autorisé : {@link #requireCurrentWorkspaceId()} lève
 * {@link MissingWorkspaceContextException} si aucun Workspace n'est positionné.</p>
 */
public final class WorkspaceContext {

    /**
     * Identifiant déterministe du Workspace unique en mode {@code SINGLE_USER} (DEP-002).
     */
    public static final UUID SINGLE_USER_WORKSPACE_ID =
            UUID.fromString("00000000-0000-0000-0000-000000000001");

    private static final ThreadLocal<UUID> CURRENT = new ThreadLocal<>();

    private WorkspaceContext() {
    }

    public static Optional<UUID> currentWorkspaceId() {
        return Optional.ofNullable(CURRENT.get());
    }

    public static UUID requireCurrentWorkspaceId() {
        UUID workspaceId = CURRENT.get();
        if (workspaceId == null) {
            throw new MissingWorkspaceContextException();
        }
        return workspaceId;
    }

    public static void runInWorkspace(UUID workspaceId, Runnable action) {
        Objects.requireNonNull(workspaceId, "workspaceId est obligatoire");
        Objects.requireNonNull(action, "action est obligatoire");
        UUID previous = CURRENT.get();
        CURRENT.set(workspaceId);
        try {
            action.run();
        } finally {
            restore(previous);
        }
    }

    public static <T> T callInWorkspace(UUID workspaceId, Callable<T> action) throws Exception {
        Objects.requireNonNull(workspaceId, "workspaceId est obligatoire");
        Objects.requireNonNull(action, "action est obligatoire");
        UUID previous = CURRENT.get();
        CURRENT.set(workspaceId);
        try {
            return action.call();
        } finally {
            restore(previous);
        }
    }

    private static void restore(UUID previous) {
        if (previous == null) {
            CURRENT.remove();
        } else {
            CURRENT.set(previous);
        }
    }
}
