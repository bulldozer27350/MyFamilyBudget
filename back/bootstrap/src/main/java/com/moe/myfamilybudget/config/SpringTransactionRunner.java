package com.moe.myfamilybudget.config;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

import javax.sql.DataSource;

import org.springframework.jdbc.datasource.DataSourceUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.moe.myfamilybudget.application.port.TransactionRunner;
import com.moe.myfamilybudget.infra.jpa.workspace.WorkspaceContext;
import com.moe.myfamilybudget.infra.jpa.workspace.WorkspaceRlsTransactionBinder;

/**
 * Implémentation Spring du port {@link TransactionRunner} (SILO-205) : un {@link TransactionTemplate} sur le
 * {@link PlatformTransactionManager} unique de l'application.
 *
 * <p>EPIC-08 : dès qu'un {@link WorkspaceContext} est actif, propage également le GUC PostgreSQL
 * {@code app.workspace_id} sur la connexion transactionnelle courante via
 * {@link WorkspaceRlsTransactionBinder} (no-op propre sur H2).</p>
 */
public class SpringTransactionRunner implements TransactionRunner {

    private final TransactionTemplate template;
    private final DataSource dataSource;
    private final WorkspaceRlsTransactionBinder rlsBinder;

    public SpringTransactionRunner(PlatformTransactionManager transactionManager) {
        this(transactionManager, null, new WorkspaceRlsTransactionBinder());
    }

    public SpringTransactionRunner(PlatformTransactionManager transactionManager,
                                   DataSource dataSource,
                                   WorkspaceRlsTransactionBinder rlsBinder) {
        this.template = new TransactionTemplate(transactionManager);
        this.dataSource = dataSource;
        this.rlsBinder = rlsBinder;
    }

    @Override
    public <T> T inTransaction(Supplier<T> action) {
        return template.execute(status -> {
            bindWorkspaceGucIfPresent();
            return action.get();
        });
    }

    private void bindWorkspaceGucIfPresent() {
        if (dataSource == null || rlsBinder == null) {
            return;
        }
        Optional<UUID> current = WorkspaceContext.currentWorkspaceId();
        if (current.isEmpty()) {
            return;
        }
        Connection connection = DataSourceUtils.getConnection(dataSource);
        try {
            rlsBinder.bind(connection, current.get());
        } catch (SQLException ex) {
            throw new IllegalStateException("Impossible de propager app.workspace_id dans la transaction", ex);
        } finally {
            DataSourceUtils.releaseConnection(connection, dataSource);
        }
    }
}
