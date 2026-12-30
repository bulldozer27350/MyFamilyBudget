package com.moe.myfamilybudget.config;

import java.io.IOException;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import com.moe.myfamilybudget.infra.jpa.workspace.WorkspaceContext;

/**
 * Initialise le {@link WorkspaceContext} pour les requêtes HTTP (DATA-003).
 *
 * <ul>
 *   <li>En mode {@link DeploymentMode#SINGLE_USER}, positionne systématiquement le Workspace unique
 *       déterministe {@link WorkspaceContext#SINGLE_USER_WORKSPACE_ID} et le nettoie en {@code finally}.</li>
 *   <li>En mode {@link DeploymentMode#MULTI_USER}, n'applique <strong>aucun</strong> Workspace implicite :
 *       seul le filtre d'authentification vérifiant la session active pourra positionner le contexte.</li>
 * </ul>
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 20)
public class WorkspaceContextFilter extends OncePerRequestFilter {

    private final DeploymentProperties deploymentProperties;

    public WorkspaceContextFilter(DeploymentProperties deploymentProperties) {
        this.deploymentProperties = deploymentProperties;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        if (deploymentProperties.getMode() == DeploymentMode.SINGLE_USER) {
            try {
                WorkspaceContext.callInWorkspace(WorkspaceContext.SINGLE_USER_WORKSPACE_ID, () -> {
                    filterChain.doFilter(request, response);
                    return null;
                });
            } catch (IOException | ServletException | RuntimeException ex) {
                throw ex;
            } catch (Exception ex) {
                throw new ServletException("Erreur lors de l'exécution dans le Workspace SINGLE_USER", ex);
            }
            return;
        }
        filterChain.doFilter(request, response);
    }
}
