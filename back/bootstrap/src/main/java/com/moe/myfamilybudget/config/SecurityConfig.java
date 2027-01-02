package com.moe.myfamilybudget.config;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;

import com.moe.myfamilybudget.domain.identity.api.IdentityUserRepositoryPort;
import com.moe.myfamilybudget.domain.identity.api.UserWorkspaceRepositoryPort;
import com.moe.myfamilybudget.domain.identity.core.auth.SessionService;

/**
 * Configuration Spring Security pilotée par {@link DeploymentMode} (DEP-002, DEP-003, AUTH-003) :
 * <ul>
 *   <li>{@link DeploymentMode#SINGLE_USER} : accès libre sans parcours de connexion ni CSRF.</li>
 *   <li>{@link DeploymentMode#MULTI_USER} : protection CSRF par cookie technique {@code XSRF-TOKEN}
 *       (exempté de bandeau de consentement CNIL), sessions stateless validées par le cookie opaque
 *       {@code MFB_SESSION} via {@link SessionAuthenticationFilter}, et refus par défaut (401)
 *       sur tout endpoint non explicitement public.</li>
 * </ul>
 */
@Configuration(proxyBeanMethods = false)
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            DeploymentProperties deploymentProperties,
            ObjectProvider<SessionService> sessionServiceProvider,
            ObjectProvider<UserWorkspaceRepositoryPort> userWorkspaceRepositoryProvider,
            ObjectProvider<IdentityUserRepositoryPort> identityUserRepositoryProvider) throws Exception {
        if (deploymentProperties.getMode() != DeploymentMode.MULTI_USER) {
            return http
                    .csrf(AbstractHttpConfigurer::disable)
                    .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                    .authorizeHttpRequests(auth -> auth.anyRequest().permitAll())
                    .addFilterBefore(new RequestCorrelationFilter(), UsernamePasswordAuthenticationFilter.class)
                    .build();
        }

        CookieCsrfTokenRepository csrfRepository = CookieCsrfTokenRepository.withHttpOnlyFalse();
        csrfRepository.setCookieName("XSRF-TOKEN");

        // Nom d'attribut nul : le cookie XSRF-TOKEN est posé à chaque réponse et le front
        // peut le renvoyer tel quel dans l'en-tête X-XSRF-TOKEN.
        CsrfTokenRequestAttributeHandler csrfHandler = new CsrfTokenRequestAttributeHandler();
        csrfHandler.setCsrfRequestAttributeName(null);

        http
                .csrf(csrf -> csrf
                        .csrfTokenRepository(csrfRepository)
                        .csrfTokenRequestHandler(csrfHandler)
                        .ignoringRequestMatchers(
                                "/auth/register",
                                "/auth/login",
                                "/auth/verify-email",
                                "/auth/verify-email/resend",
                                "/auth/password-reset/**",
                                "/invitations/accept"))
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(ex -> ex.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
                .authorizeHttpRequests(auth -> auth
                        // Front statique embarqué : aucune donnée utilisateur, les API restent protégées.
                        .requestMatchers(HttpMethod.GET,
                                "/", "/*.html", "/*.js", "/manifest.json",
                                "/css/**", "/js/**", "/icons/**", "/assets/**", "/videos/**")
                        .permitAll()
                        .requestMatchers(
                                "/error",
                                "/actuator/health",
                                "/actuator/info",
                                "/auth/register",
                                "/auth/login",
                                "/auth/verify-email",
                                "/auth/verify-email/resend",
                                "/auth/password-reset/**",
                                "/invitations/accept")
                        .permitAll()
                        // Réservé au futur tableau de bord d'observabilité (logs, événements de
                        // sécurité de tous les Workspaces) : jamais accessible à un simple
                        // utilisateur, même authentifié. Le rôle ADMIN n'est jamais attribuable par
                        // un endpoint applicatif (voir UserRole, AdminBootstrapRunner).
                        .requestMatchers("/admin/**").hasRole("ADMIN")
                        .anyRequest().authenticated());

        SessionService sessionService = sessionServiceProvider.getIfAvailable();
        UserWorkspaceRepositoryPort userWorkspaceRepo = userWorkspaceRepositoryProvider.getIfAvailable();
        IdentityUserRepositoryPort identityUserRepo = identityUserRepositoryProvider.getIfAvailable();
        if (sessionService != null && userWorkspaceRepo != null && identityUserRepo != null) {
            http.addFilterBefore(
                    new SessionAuthenticationFilter(sessionService, userWorkspaceRepo, identityUserRepo),
                    UsernamePasswordAuthenticationFilter.class);
            // Doit s'exécuter avant SessionAuthenticationFilter (anchor enregistré juste au-dessus)
            // pour que le requestId soit déjà posé en MDC quand celui-ci y ajoute userId/workspaceId.
            http.addFilterBefore(new RequestCorrelationFilter(), SessionAuthenticationFilter.class);
        } else {
            http.addFilterBefore(new RequestCorrelationFilter(), UsernamePasswordAuthenticationFilter.class);
        }

        return http.build();
    }
}
