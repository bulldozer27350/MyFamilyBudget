package com.moe.myfamilybudget.infra.jpa.workspace;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

/**
 * Initialise le GUC PostgreSQL {@code app.workspace_id} dans la transaction courante
 * ({@code is_local = true}) pour activer les politiques Row-Level Security (DATA-002).
 *
 * <p>Sans effet sur les autres moteurs (notamment H2 utilisé pour les tests rapides).</p>
 */
public final class WorkspaceRlsTransactionBinder {

    public static final String GUC_WORKSPACE_ID = "app.workspace_id";
    public static final String SET_CONFIG_SQL = "SELECT set_config('app.workspace_id', ?, true)";

    private WorkspaceRlsTransactionBinder() {
    }

    /**
     * Lie le Workspace courant à la transaction PostgreSQL de {@code connection}.
     *
     * @throws MissingWorkspaceContextException si aucun Workspace n'est actif
     */
    public static boolean bindCurrent(Connection connection) throws SQLException {
        return bind(connection, WorkspaceContext.requireCurrentWorkspaceId());
    }

    /**
     * Lie explicitement {@code workspaceId} à la transaction PostgreSQL de {@code connection}.
     *
     * @return {@code true} si {@code set_config} a été exécuté (PostgreSQL), {@code false} sinon
     */
    public static boolean bind(Connection connection, UUID workspaceId) throws SQLException {
        Objects.requireNonNull(connection, "connection est obligatoire");
        Objects.requireNonNull(workspaceId, "workspaceId est obligatoire");

        String product = connection.getMetaData().getDatabaseProductName();
        if (product == null || !product.toLowerCase(Locale.ROOT).contains("postgresql")) {
            return false;
        }
        try (PreparedStatement statement = connection.prepareStatement(SET_CONFIG_SQL)) {
            statement.setString(1, workspaceId.toString());
            statement.execute();
        }
        return true;
    }
}
