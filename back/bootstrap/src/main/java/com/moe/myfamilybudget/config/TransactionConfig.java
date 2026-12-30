package com.moe.myfamilybudget.config;

import javax.sql.DataSource;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;

import com.moe.myfamilybudget.application.port.SiloMutationLock;
import com.moe.myfamilybudget.application.port.TransactionRunner;
import com.moe.myfamilybudget.infra.jpa.workspace.WorkspaceRlsTransactionBinder;

/**
 * Câblage des ports {@link TransactionRunner} (SILO-205) et {@link SiloMutationLock} (SILO-206) de l'application ;
 * vit dans le module bootstrap (R-91, SILO-330).
 */
@Configuration(proxyBeanMethods = false)
public class TransactionConfig {

    @Bean
    public WorkspaceRlsTransactionBinder workspaceRlsTransactionBinder() {
        return new WorkspaceRlsTransactionBinder();
    }

    @Bean
    public TransactionRunner transactionRunner(PlatformTransactionManager transactionManager,
                                               DataSource dataSource,
                                               WorkspaceRlsTransactionBinder rlsBinder) {
        return new SpringTransactionRunner(transactionManager, dataSource, rlsBinder);
    }

    /**
     * R-60 : ne relaie plus le verrou global du cache (plus aucune écriture de production ne passe
     * par le modèle complet depuis R-20/R-30/R-40/R-42) ; {@code GlobalCacheLockRelay} est retiré.
     */
    @Bean
    public SiloMutationLock siloMutationLock() {
        return new SiloMutationLockRegistry();
    }
}
