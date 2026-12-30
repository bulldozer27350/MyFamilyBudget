package com.moe.myfamilybudget.infra.jpa.workspace;

/**
 * Levée lorsqu'une opération scopée Workspace est exécutée sans contexte actif
 * dans {@link WorkspaceContext} (aucun fallback silencieux ; DATA-003).
 */
public class MissingWorkspaceContextException extends IllegalStateException {

    public MissingWorkspaceContextException() {
        super("Aucun Workspace actif n'est défini dans WorkspaceContext.");
    }
}
