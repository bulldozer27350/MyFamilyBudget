package com.moe.myfamilybudget.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import jakarta.servlet.FilterChain;
import jakarta.servlet.http.Cookie;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

import com.moe.myfamilybudget.domain.identity.api.EmailAddress;
import com.moe.myfamilybudget.domain.identity.api.IdentityUser;
import com.moe.myfamilybudget.domain.identity.api.IdentityUserRepositoryPort;
import com.moe.myfamilybudget.domain.identity.api.UserRole;
import com.moe.myfamilybudget.domain.identity.api.UserWorkspace;
import com.moe.myfamilybudget.domain.identity.api.UserWorkspaceRepositoryPort;
import com.moe.myfamilybudget.domain.identity.api.auth.UserSession;
import com.moe.myfamilybudget.domain.identity.core.auth.SessionService;
import com.moe.myfamilybudget.infra.jpa.workspace.WorkspaceContext;

class SecurityConfigCookieTest {

    @AfterEach
    void cleanup() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("SessionAuthenticationFilter résout et nettoie WorkspaceContext à partir du cookie MFB_SESSION")
    void authenticatesAndSetsWorkspaceFromSessionCookie() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID workspaceId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        Instant now = Instant.now();

        SessionService sessionService = mock(SessionService.class);
        UserWorkspaceRepositoryPort membershipRepo = mock(UserWorkspaceRepositoryPort.class);

        IdentityUserRepositoryPort identityUserRepo = mock(IdentityUserRepositoryPort.class);

        when(sessionService.validateAndTouch("raw-opaque-token")).thenReturn(Optional.of(
                new UserSession(sessionId, userId, "hash", now, now, now.plusSeconds(3600), null)));
        when(membershipRepo.findByUserId(userId)).thenReturn(Optional.of(
                new UserWorkspace(UUID.randomUUID(), userId, workspaceId, sessionId, true, now, now)));
        when(identityUserRepo.findById(userId)).thenReturn(Optional.of(
                new IdentityUser(userId, new EmailAddress("user@example.fr"), true, "hash", now, now, UserRole.USER)));

        SessionAuthenticationFilter filter =
                new SessionAuthenticationFilter(sessionService, membershipRepo, identityUserRepo);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setCookies(new Cookie(SessionAuthenticationFilter.SESSION_COOKIE_NAME, "raw-opaque-token"));

        AtomicReference<UUID> seenWorkspace = new AtomicReference<>();
        AtomicReference<Object> seenPrincipal = new AtomicReference<>();
        FilterChain chain = (req, res) -> {
            seenWorkspace.set(WorkspaceContext.requireCurrentWorkspaceId());
            seenPrincipal.set(SecurityContextHolder.getContext().getAuthentication().getPrincipal());
        };

        filter.doFilter(request, new MockHttpServletResponse(), chain);

        assertThat(seenWorkspace.get()).isEqualTo(workspaceId);
        assertThat(seenPrincipal.get()).isInstanceOf(SessionAuthenticationFilter.AuthenticatedPrincipal.class);
        assertThat(WorkspaceContext.currentWorkspaceId()).isEmpty();
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    @DisplayName("SessionAuthenticationFilter ignore un cookie invalide sans définir de Workspace")
    void ignoresInvalidCookie() throws Exception {
        SessionService sessionService = mock(SessionService.class);
        UserWorkspaceRepositoryPort membershipRepo = mock(UserWorkspaceRepositoryPort.class);
        IdentityUserRepositoryPort identityUserRepo = mock(IdentityUserRepositoryPort.class);
        when(sessionService.validateAndTouch(any())).thenReturn(Optional.empty());

        SessionAuthenticationFilter filter =
                new SessionAuthenticationFilter(sessionService, membershipRepo, identityUserRepo);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setCookies(new Cookie(SessionAuthenticationFilter.SESSION_COOKIE_NAME, "invalid"));

        AtomicReference<Boolean> present = new AtomicReference<>();
        filter.doFilter(request, new MockHttpServletResponse(),
                (req, res) -> present.set(WorkspaceContext.currentWorkspaceId().isPresent()));

        assertThat(present.get()).isFalse();
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }
}
