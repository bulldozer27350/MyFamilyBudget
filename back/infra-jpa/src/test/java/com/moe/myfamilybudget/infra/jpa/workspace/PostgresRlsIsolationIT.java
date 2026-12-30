package com.moe.myfamilybudget.infra.jpa.workspace;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Test d'intégration PostgreSQL réel vérifiant l'isolation Row-Level Security (RLS)
 * avec {@link WorkspaceRlsTransactionBinder} et un rôle applicatif non-superuser / non-BYPASSRLS
 * (TEST-001, DATA-002).
 *
 * <p>Nécessite Docker et un premier téléchargement des artefacts {@code org.testcontainers:postgresql}.</p>
 */
@Tag("postgres-rls")
@Testcontainers(disabledWithoutDocker = true)
class PostgresRlsIsolationIT {

    private static final UUID WORKSPACE_A = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID WORKSPACE_B = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final String APP_USER = "mfb_app";
    private static final String APP_PASS = "mfb_app_test_password";

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    private static final WorkspaceRlsTransactionBinder BINDER = new WorkspaceRlsTransactionBinder();

    @BeforeAll
    static void initSchemaAndRole() throws SQLException {
        try (Connection admin = POSTGRES.createConnection("");
             Statement stmt = admin.createStatement()) {
            stmt.execute("""
                    CREATE ROLE mfb_app LOGIN PASSWORD 'mfb_app_test_password'
                    NOSUPERUSER NOCREATEDB NOCREATEROLE NOBYPASSRLS;
                    """);
            stmt.execute("""
                    CREATE TABLE rls_sample_item (
                        id BIGSERIAL PRIMARY KEY,
                        workspace_id UUID NOT NULL,
                        label VARCHAR(128) NOT NULL
                    );
                    """);
            stmt.execute("ALTER TABLE rls_sample_item ENABLE ROW LEVEL SECURITY;");
            stmt.execute("ALTER TABLE rls_sample_item FORCE ROW LEVEL SECURITY;");
            stmt.execute("""
                    CREATE POLICY workspace_isolation_rls_sample_item ON rls_sample_item
                        USING (workspace_id = NULLIF(current_setting('app.workspace_id', true), '')::uuid)
                        WITH CHECK (workspace_id = NULLIF(current_setting('app.workspace_id', true), '')::uuid);
                    """);
            stmt.execute("GRANT USAGE ON SCHEMA public TO " + APP_USER + ";");
            stmt.execute("GRANT SELECT, INSERT, UPDATE, DELETE ON rls_sample_item TO " + APP_USER + ";");
            stmt.execute("GRANT USAGE, SELECT ON SEQUENCE rls_sample_item_id_seq TO " + APP_USER + ";");

            try (PreparedStatement insert = admin.prepareStatement(
                    "INSERT INTO rls_sample_item (workspace_id, label) VALUES (?, ?)")) {
                insert.setObject(1, WORKSPACE_A);
                insert.setString(2, "item-a");
                insert.executeUpdate();

                insert.setObject(1, WORKSPACE_B);
                insert.setString(2, "item-b");
                insert.executeUpdate();
            }
        }
    }

    @Test
    @DisplayName("Sans GUC app.workspace_id, le rôle applicatif ne voit aucune ligne")
    void seesNothingWithoutWorkspaceGuc() throws SQLException {
        try (Connection conn = openAppConnection()) {
            conn.setAutoCommit(false);
            assertThat(readLabels(conn)).isEmpty();
            conn.rollback();
        }
    }

    @Test
    @DisplayName("Chaque Workspace ne voit que ses propres lignes via WorkspaceRlsTransactionBinder")
    void isolatesReadsByWorkspace() throws SQLException {
        try (Connection conn = openAppConnection()) {
            conn.setAutoCommit(false);
            assertThat(BINDER.bind(conn, WORKSPACE_A)).isTrue();
            assertThat(readLabels(conn)).containsExactly("item-a");
            conn.rollback();

            assertThat(BINDER.bind(conn, WORKSPACE_B)).isTrue();
            assertThat(readLabels(conn)).containsExactly("item-b");
            conn.rollback();
        }
    }

    @Test
    @DisplayName("WITH CHECK refuse l'insertion d'une ligne appartenant à un autre Workspace")
    void rejectsCrossWorkspaceInsert() throws SQLException {
        try (Connection conn = openAppConnection()) {
            conn.setAutoCommit(false);
            assertThat(BINDER.bind(conn, WORKSPACE_A)).isTrue();

            assertThatThrownBy(() -> {
                try (PreparedStatement insert = conn.prepareStatement(
                        "INSERT INTO rls_sample_item (workspace_id, label) VALUES (?, ?)")) {
                    insert.setObject(1, WORKSPACE_B);
                    insert.setString(2, "forbidden-cross-tenant");
                    insert.executeUpdate();
                }
            }).isInstanceOf(SQLException.class);

            conn.rollback();
        }
    }

    private static Connection openAppConnection() throws SQLException {
        return DriverManager.getConnection(POSTGRES.getJdbcUrl(), APP_USER, APP_PASS);
    }

    private static List<String> readLabels(Connection conn) throws SQLException {
        List<String> labels = new ArrayList<>();
        try (Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("SELECT label FROM rls_sample_item ORDER BY label")) {
            while (rs.next()) {
                labels.add(rs.getString(1));
            }
        }
        return labels;
    }
}
