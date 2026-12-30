package com.moe.myfamilybudget.infra.jpa.workspace;

import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorkspaceContextTest {

    @Test
    void throwsWhenNoWorkspaceIsSet() {
        assertTrue(WorkspaceContext.currentWorkspaceId().isEmpty());
        assertThrows(MissingWorkspaceContextException.class, WorkspaceContext::requireCurrentWorkspaceId);
    }

    @Test
    void supportsNestedScopesAndCleansUpOnException() {
        UUID wsA = UUID.randomUUID();
        UUID wsB = UUID.randomUUID();

        WorkspaceContext.runInWorkspace(wsA, () -> {
            assertEquals(wsA, WorkspaceContext.requireCurrentWorkspaceId());
            assertThrows(RuntimeException.class, () -> WorkspaceContext.runInWorkspace(wsB, () -> {
                assertEquals(wsB, WorkspaceContext.requireCurrentWorkspaceId());
                throw new RuntimeException("boom");
            }));
            assertEquals(wsA, WorkspaceContext.requireCurrentWorkspaceId());
        });

        assertTrue(WorkspaceContext.currentWorkspaceId().isEmpty());
    }

    @Test
    void exposesDeterministicSingleUserWorkspaceId() {
        assertEquals(
                UUID.fromString("00000000-0000-0000-0000-000000000001"),
                WorkspaceContext.SINGLE_USER_WORKSPACE_ID);
    }
}
