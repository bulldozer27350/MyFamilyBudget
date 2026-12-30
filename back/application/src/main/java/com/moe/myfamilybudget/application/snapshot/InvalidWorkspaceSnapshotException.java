package com.moe.myfamilybudget.application.snapshot;

import java.util.List;

/**
 * Exception levée avant toute écriture lorsqu'un export JSON de Workspace est invalide
 * (format, version ou référence interne cassée) (MIG-002).
 */
public class InvalidWorkspaceSnapshotException extends RuntimeException {

    private final List<String> errors;

    public InvalidWorkspaceSnapshotException(List<String> errors) {
        super("Export de Workspace invalide : " + String.join(" ; ", errors));
        this.errors = List.copyOf(errors);
    }

    public List<String> getErrors() {
        return errors;
    }
}
