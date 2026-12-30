package com.moe.myfamilybudget.config;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;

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
            ObjectProvider<UserWorkspaceRepositoryPort> userWorkspaceRepositoryProvider) throws Exception {
        if (deploymentProperties.getMode() != DeploymentMode.MULTI_USER) {
            return http
                    .csrf(AbstractHttpConfigurer::disable)
                    .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                    .authorizeHttpRequests(auth -> auth.anyRequest().permitAll())
                    .build();
        }

        CookieCsrfTokenRepository csrfRepository = CookieCsrfTokenRepository.withHttpOnlyFalse();
        csrfRepository.setCookieName("XSRF-TOKEN");

        http
                .csrf(csrf -> csrf
                        .csrfTokenRepository(csrfRepository)
                        .ignoringRequestMatchers(
                                "/auth/register",
                                "/auth/login",
                                "/auth/verify-email",
                                "/auth/password-reset/**",
                                "/invitations/accept"))
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(ex -> ex.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(
                                "/actuator/health",
                                "/actuator/info",
                                "/auth/register",
                                "/auth/login",
                                "/auth/verify-email",
                                "/auth/password-reset/**",
                                "/invitations/accept")
                        .permitAll()
                        .anyRequest().authenticated());

        SessionService sessionService = sessionServiceProvider.getIfAvailable();
        UserWorkspaceRepositoryPort userWorkspaceRepo = userWorkspaceRepositoryProvider.getIfAvailable();
        if (sessionService != null && userWorkspaceRepo != null) {
            http.addFilterBefore(
                    new SessionAuthenticationFilter(sessionService, userWorkspaceRepo),
                    UsernamePasswordAuthenticationFilter.class);
        }

        return http.build();
    }
}
