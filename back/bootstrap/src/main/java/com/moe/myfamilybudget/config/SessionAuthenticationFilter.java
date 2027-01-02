package com.moe.myfamilybudget.config;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.slf4j.MDC;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import com.moe.myfamilybudget.domain.identity.api.IdentityUser;
import com.moe.myfamilybudget.domain.identity.api.IdentityUserRepositoryPort;
import com.moe.myfamilybudget.domain.identity.api.UserRole;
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
    private static final String MDC_USER_ID = "userId";
    private static final String MDC_WORKSPACE_ID = "workspaceId";

    private final SessionService sessionService;
    private final UserWorkspaceRepositoryPort userWorkspaceRepository;
    private final IdentityUserRepositoryPort identityUserRepository;

    public SessionAuthenticationFilter(SessionService sessionService,
                                       UserWorkspaceRepositoryPort userWorkspaceRepository,
                                       IdentityUserRepositoryPort identityUserRepository) {
        this.sessionService = sessionService;
        this.userWorkspaceRepository = userWorkspaceRepository;
        this.identityUserRepository = identityUserRepository;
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

        // Rôle résolu une fois par requête, repris à la fois dans les autorités Spring Security
        // (ce qui fait foi pour hasRole("ADMIN")) et dans AuthenticatedPrincipal (confort pour les
        // contrôleurs) : une seule source, les deux ne peuvent donc pas diverger.
        UserRole role = identityUserRepository.findById(session.userId())
                .map(IdentityUser::role)
                .orElse(UserRole.USER);
        List<SimpleGrantedAuthority> authorities = new ArrayList<>();
        authorities.add(new SimpleGrantedAuthority("ROLE_USER"));
        if (role == UserRole.ADMIN) {
            authorities.add(new SimpleGrantedAuthority("ROLE_ADMIN"));
        }

        AuthenticatedPrincipal principal = new AuthenticatedPrincipal(session.userId(), workspaceId, session.id(), role);
        UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                principal, null, authorities);
        SecurityContextHolder.getContext().setAuthentication(auth);

        // Repris par toutes les lignes de log émises pendant le traitement de cette requête
        // (voir RequestCorrelationFilter pour le requestId posé en amont) : sans ça, impossible de
        // relier une erreur applicative à l'utilisateur ou au Workspace concerné depuis les logs
        // seuls, sans aller chercher en base.
        MDC.put(MDC_USER_ID, session.userId().toString());
        MDC.put(MDC_WORKSPACE_ID, workspaceId.toString());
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
            MDC.remove(MDC_USER_ID);
            MDC.remove(MDC_WORKSPACE_ID);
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

    public record AuthenticatedPrincipal(UUID userId, UUID workspaceId, UUID sessionId, UserRole role) {
    }
}
