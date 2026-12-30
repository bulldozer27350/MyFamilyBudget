package com.moe.myfamilybudget.config;

import java.time.Clock;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.moe.myfamilybudget.domain.identity.api.IdentityUserRepositoryPort;
import com.moe.myfamilybudget.domain.identity.api.UserWorkspaceRepositoryPort;
import com.moe.myfamilybudget.domain.identity.api.auth.AuthPolicy;
import com.moe.myfamilybudget.domain.identity.api.auth.PasswordHasherPort;
import com.moe.myfamilybudget.domain.identity.api.auth.SecurityAuditRepositoryPort;
import com.moe.myfamilybudget.domain.identity.api.auth.UserSessionRepositoryPort;
import com.moe.myfamilybudget.domain.identity.api.auth.WorkspaceSessionService;
import com.moe.myfamilybudget.domain.identity.api.invitation.InvitationPolicy;
import com.moe.myfamilybudget.domain.identity.api.invitation.WorkspaceInvitationRepositoryPort;
import com.moe.myfamilybudget.domain.identity.api.invitation.WorkspaceInvitationService;
import com.moe.myfamilybudget.domain.identity.api.lifecycle.AccountLifecycleService;
import com.moe.myfamilybudget.domain.identity.api.lifecycle.LifecyclePolicy;
import com.moe.myfamilybudget.domain.identity.core.auth.Argon2PasswordHasher;
import com.moe.myfamilybudget.domain.identity.core.auth.DefaultWorkspaceSessionService;
import com.moe.myfamilybudget.domain.identity.core.auth.OpaqueTokenService;
import com.moe.myfamilybudget.domain.identity.core.auth.SecurityAuditService;
import com.moe.myfamilybudget.domain.identity.core.auth.SessionService;
import com.moe.myfamilybudget.domain.identity.core.invitation.DefaultWorkspaceInvitationService;
import com.moe.myfamilybudget.domain.identity.core.lifecycle.DefaultAccountLifecycleService;
import com.moe.myfamilybudget.domain.identity.core.lifecycle.LifecycleStorePort;

/**
 * Câblage des services {@code identity-core} en mode {@code MULTI_USER} uniquement (DEP-003).
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "myfamilybudget.deployment.mode", havingValue = "MULTI_USER")
public class MultiUserIdentityConfig {

    @Bean
    public Clock identityClock() {
        return Clock.systemUTC();
    }

    @Bean
    public AuthPolicy authPolicy() {
        return AuthPolicy.defaults();
    }

    @Bean
    public InvitationPolicy invitationPolicy() {
        return InvitationPolicy.defaults();
    }

    @Bean
    public LifecyclePolicy lifecyclePolicy() {
        return LifecyclePolicy.defaults();
    }

    @Bean
    public OpaqueTokenService opaqueTokenService() {
        return new OpaqueTokenService();
    }

    @Bean
    public PasswordHasherPort passwordHasherPort() {
        return new Argon2PasswordHasher();
    }

    @Bean
    public SecurityAuditService securityAuditService(SecurityAuditRepositoryPort repository, Clock identityClock) {
        return new SecurityAuditService(repository, identityClock);
    }

    @Bean
    public SessionService sessionService(UserSessionRepositoryPort repository,
                                         OpaqueTokenService tokenService,
                                         SecurityAuditService auditService,
                                         AuthPolicy authPolicy,
                                         Clock identityClock) {
        return new SessionService(repository, tokenService, auditService, authPolicy, identityClock);
    }

    @Bean
    public WorkspaceSessionService workspaceSessionService(UserWorkspaceRepositoryPort userWorkspaceRepository,
                                                           UserSessionRepositoryPort sessionRepository,
                                                           SecurityAuditService auditService,
                                                           AuthPolicy authPolicy,
                                                           Clock identityClock) {
        return new DefaultWorkspaceSessionService(
                userWorkspaceRepository, sessionRepository, auditService, authPolicy, identityClock);
    }

    @Bean
    public WorkspaceInvitationService workspaceInvitationService(
            WorkspaceInvitationRepositoryPort invitationRepository,
            IdentityUserRepositoryPort userRepository,
            UserWorkspaceRepositoryPort userWorkspaceRepository,
            OpaqueTokenService tokenService,
            SecurityAuditService auditService,
            InvitationPolicy invitationPolicy,
            Clock identityClock) {
        return new DefaultWorkspaceInvitationService(
                invitationRepository, userRepository, userWorkspaceRepository,
                tokenService, auditService, invitationPolicy, identityClock);
    }

    @Bean
    public AccountLifecycleService accountLifecycleService(LifecycleStorePort lifecycleStore,
                                                           SecurityAuditService auditService,
                                                           LifecyclePolicy lifecyclePolicy,
                                                           Clock identityClock) {
        return new DefaultAccountLifecycleService(lifecycleStore, auditService, lifecyclePolicy, identityClock);
    }
}
