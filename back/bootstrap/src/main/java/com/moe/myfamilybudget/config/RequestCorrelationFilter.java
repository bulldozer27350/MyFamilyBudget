package com.moe.myfamilybudget.config;

import java.io.IOException;
import java.util.UUID;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.slf4j.MDC;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Pose un identifiant de corrélation ({@value #MDC_REQUEST_ID}) dans le MDC pour chaque requête,
 * repris par toutes les lignes de log émises pendant son traitement — y compris par
 * {@link SessionAuthenticationFilter}, qui y ajoute {@code userId}/{@code workspaceId} une fois la
 * session authentifiée résolue (mode {@code MULTI_USER}).
 *
 * <p>Sans cet identifiant, impossible de relier entre elles, dans les logs, les lignes produites par
 * une même requête HTTP (plusieurs composants journalisent indépendamment au fil du traitement) :
 * préalable nécessaire à tout diagnostic depuis un futur tableau de bord d'observabilité.
 *
 * <p>Réutilise l'en-tête {@value #REQUEST_ID_HEADER} s'il est déjà fourni par l'appelant (proxy,
 * reverse-proxy) plutôt que d'en générer systématiquement un nouveau, et le renvoie toujours dans la
 * réponse pour permettre au client de le rapprocher d'une erreur rapportée.
 */
public class RequestCorrelationFilter extends OncePerRequestFilter {

    public static final String REQUEST_ID_HEADER = "X-Request-Id";
    public static final String MDC_REQUEST_ID = "requestId";

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String requestId = request.getHeader(REQUEST_ID_HEADER);
        if (requestId == null || requestId.isBlank()) {
            requestId = UUID.randomUUID().toString();
        }
        response.setHeader(REQUEST_ID_HEADER, requestId);
        MDC.put(MDC_REQUEST_ID, requestId);
        try {
            filterChain.doFilter(request, response);
        } finally {
            MDC.remove(MDC_REQUEST_ID);
        }
    }
}
