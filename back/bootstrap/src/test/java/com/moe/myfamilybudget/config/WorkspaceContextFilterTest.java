package com.moe.myfamilybudget.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import jakarta.servlet.FilterChain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import com.moe.myfamilybudget.infra.jpa.workspace.WorkspaceContext;

class WorkspaceContextFilterTest {

    @Test
    @DisplayName("SINGLE_USER positionne SINGLE_USER_WORKSPACE_ID pendant la requête et nettoie ensuite")
    void setsAndCleansWorkspaceInSingleUserMode() throws Exception {
        DeploymentProperties props = new DeploymentProperties();
        props.setMode(DeploymentMode.SINGLE_USER);
        WorkspaceContextFilter filter = new WorkspaceContextFilter(props);

        AtomicReference<UUID> seen = new AtomicReference<>();
        FilterChain chain = (req, res) -> seen.set(WorkspaceContext.requireCurrentWorkspaceId());

        filter.doFilter(new MockHttpServletRequest(), new MockHttpServletResponse(), chain);

        assertThat(seen.get()).isEqualTo(WorkspaceContext.SINGLE_USER_WORKSPACE_ID);
        assertThat(WorkspaceContext.currentWorkspaceId()).isEmpty();
    }

    @Test
    @DisplayName("MULTI_USER ne positionne aucun Workspace implicite")
    void doesNotSetImplicitWorkspaceInMultiUserMode() throws Exception {
        DeploymentProperties props = new DeploymentProperties();
        props.setMode(DeploymentMode.MULTI_USER);
        WorkspaceContextFilter filter = new WorkspaceContextFilter(props);

        AtomicReference<Boolean> present = new AtomicReference<>();
        FilterChain chain = (req, res) -> present.set(WorkspaceContext.currentWorkspaceId().isPresent());

        filter.doFilter(new MockHttpServletRequest(), new MockHttpServletResponse(), chain);

        assertThat(present.get()).isFalse();
    }

    @Test
    @DisplayName("SINGLE_USER nettoie le WorkspaceContext même si la chaîne lève une exception")
    void cleansWorkspaceOnException() {
        DeploymentProperties props = new DeploymentProperties();
        props.setMode(DeploymentMode.SINGLE_USER);
        WorkspaceContextFilter filter = new WorkspaceContextFilter(props);

        FilterChain chain = (req, res) -> {
            throw new IllegalStateException("boom");
        };

        assertThatThrownBy(() -> filter.doFilter(new MockHttpServletRequest(), new MockHttpServletResponse(), chain))
                .isInstanceOf(IllegalStateException.class);
        assertThat(WorkspaceContext.currentWorkspaceId()).isEmpty();
    }
}
