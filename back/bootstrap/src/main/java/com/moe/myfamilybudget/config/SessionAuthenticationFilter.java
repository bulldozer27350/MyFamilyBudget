package com.moe.myfamilybudget.config;

import java.io.IOException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import com.moe.myfamilybudget.domain.identity.api.UserWorkspace;
import com.moe.myfamilybudget.domain.identity.api.UserWorkspaceRepositoryPort;
import com.moe.myfamilybudget.domain.identity.api.auth.UserSession;
import com.moe.myfamilybudget.domain.identity.core.auth.SessionService;
import com.moe.myfamilybudget.infra.jpa.workspace.WorkspaceContext;

/**
 * Authentifie les requêtes {@code MULTI_USER} via le cookie technique opaque {@value #SESSION_COOKIE_NAME},
 * vérifie la session côté {@code identity-core}, et positionne le {@link WorkspaceContext}
 * pour la durée de la requête (AUTH-003, DATA-003).
 *
 * <p>Cookie strictement nécessaire à l'authentification (exempté de bandeau de consentement CNIL).</p>
 */
public class SessionAuthenticationFilter extends OncePerRequestFilter {

    public static final String SESSION_COOKIE_NAME = "MFB_SESSION";

    private final SessionService sessionService;
    private final UserWorkspaceRepositoryPort userWorkspaceRepository;

    public SessionAuthenticationFilter(SessionService sessionService,
                                       UserWorkspaceRepositoryPort userWorkspaceRepository) {
        this.sessionService = sessionService;
        this.userWorkspaceRepository = userWorkspaceRepository;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String rawToken = extractSessionCookie(request);
        if (rawToken == null || rawToken.isBlank()) {
            filterChain.doFilter(request, response);
            return;
        }

        Optional<UserSession> validSession = sessionService.validateAndTouch(rawToken);
        if (validSession.isEmpty()) {
            filterChain.doFilter(request, response);
            return;
        }

        UserSession session = validSession.get();
        Optional<UserWorkspace> membership = userWorkspaceRepository.findByUserId(session.userId()).stream()
                .filter(UserWorkspace::enabled)
                .filter(m -> session.id().equals(m.sessionId()))
                .findFirst();

        if (membership.isEmpty()) {
            filterChain.doFilter(request, response);
            return;
        }

        UUID workspaceId = membership.get().workspaceId();
        AuthenticatedPrincipal principal = new AuthenticatedPrincipal(session.userId(), workspaceId, session.id());
        UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                principal, null, List.of(new SimpleGrantedAuthority("ROLE_USER")));
        SecurityContextHolder.getContext().setAuthentication(auth);

        try {
            WorkspaceContext.callInWorkspace(workspaceId, () -> {
                filterChain.doFilter(request, response);
                return null;
            });
        } catch (IOException | ServletException | RuntimeException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new ServletException("Erreur lors de l'exécution dans le Workspace authentifié", ex);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private static String extractSessionCookie(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        for (Cookie cookie : cookies) {
            if (SESSION_COOKIE_NAME.equals(cookie.getName())) {
                return cookie.getValue();
            }
        }
        return null;
    }

    public record AuthenticatedPrincipal(UUID userId, UUID workspaceId, UUID sessionId) {
    }
}
