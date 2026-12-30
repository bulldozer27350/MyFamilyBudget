package com.moe.myfamilybudget.infra.jpa.workspace;

import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.PreparedStatement;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorkspaceRlsTransactionBinderTest {

    @Test
    void bindsGucOnPostgresConnection() throws Exception {
        List<String> executedSql = new ArrayList<>();
        List<String> boundValues = new ArrayList<>();
        Connection pgConnection = stubConnection("PostgreSQL", executedSql, boundValues);
        UUID workspaceId = UUID.randomUUID();

        boolean bound = WorkspaceContext.callInWorkspace(
                workspaceId, () -> WorkspaceRlsTransactionBinder.bindCurrent(pgConnection));

        assertTrue(bound);
        assertEquals(List.of(WorkspaceRlsTransactionBinder.SET_CONFIG_SQL), executedSql);
        assertEquals(List.of(workspaceId.toString()), boundValues);
    }

    @Test
    void isNoOpOnH2Connection() throws Exception {
        List<String> executedSql = new ArrayList<>();
        List<String> boundValues = new ArrayList<>();
        Connection h2Connection = stubConnection("H2", executedSql, boundValues);

        boolean bound = WorkspaceRlsTransactionBinder.bind(h2Connection, UUID.randomUUID());

        assertFalse(bound);
        assertTrue(executedSql.isEmpty());
    }

    @Test
    void failsFastWhenBindingCurrentWithoutWorkspaceContext() {
        Connection pgConnection = stubConnection("PostgreSQL", new ArrayList<>(), new ArrayList<>());
        assertThrows(
                MissingWorkspaceContextException.class,
                () -> WorkspaceRlsTransactionBinder.bindCurrent(pgConnection));
    }

    private static Connection stubConnection(
            String productName, List<String> executedSql, List<String> boundValues) {
        DatabaseMetaData metaData = (DatabaseMetaData) Proxy.newProxyInstance(
                DatabaseMetaData.class.getClassLoader(),
                new Class<?>[]{DatabaseMetaData.class},
                (proxy, method, args) -> "getDatabaseProductName".equals(method.getName()) ? productName : null);

        PreparedStatement statement = (PreparedStatement) Proxy.newProxyInstance(
                PreparedStatement.class.getClassLoader(),
                new Class<?>[]{PreparedStatement.class},
                (proxy, method, args) -> {
                    if ("setString".equals(method.getName()) && args != null && args.length == 2) {
                        boundValues.add((String) args[1]);
                        return null;
                    }
                    if ("execute".equals(method.getName())) {
                        return Boolean.TRUE;
                    }
                    return null;
                });

        return (Connection) Proxy.newProxyInstance(
                Connection.class.getClassLoader(),
                new Class<?>[]{Connection.class},
                (proxy, method, args) -> {
                    if ("getMetaData".equals(method.getName())) {
                        return metaData;
                    }
                    if ("prepareStatement".equals(method.getName()) && args != null && args.length == 1) {
                        executedSql.add((String) args[0]);
                        return statement;
                    }
                    return null;
                });
    }
}
