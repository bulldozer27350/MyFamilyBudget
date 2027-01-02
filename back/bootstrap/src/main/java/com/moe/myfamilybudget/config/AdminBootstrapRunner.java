package com.moe.myfamilybudget.config;

import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import com.moe.myfamilybudget.domain.identity.api.EmailAddress;
import com.moe.myfamilybudget.domain.identity.api.IdentityUser;
import com.moe.myfamilybudget.domain.identity.api.IdentityUserRepositoryPort;
import com.moe.myfamilybudget.domain.identity.api.UserRole;
import com.moe.myfamilybudget.domain.identity.api.auth.SecurityEventType;
import com.moe.myfamilybudget.domain.identity.core.auth.SecurityAuditService;

/**
 * Promeut au démarrage l'utilisateur dont l'e-mail est donné par
 * {@code myfamilybudget.security.admin-email} ({@code MYFAMILYBUDGET_ADMIN_EMAIL}) au rôle
 * {@link UserRole#ADMIN} — seul mécanisme d'attribution de ce rôle : aucun endpoint applicatif ne
 * permet à un utilisateur de se l'attribuer ou de l'attribuer à un tiers (réservé aux
 * fonctionnalités d'administration transverses, futur tableau de bord d'observabilité notamment).
 * Cette adresse est une variable d'environnement côté serveur, donc sous le seul contrôle de
 * l'opérateur de l'instance, jamais d'un appelant HTTP.
 *
 * <p>Ré-exécuté (et idempotent) à chaque démarrage. Si le compte correspondant n'existe pas encore
 * (variable positionnée avant l'inscription de l'opérateur), la promotion est simplement différée
 * au prochain démarrage suivant cette inscription — sans faire échouer celui-ci, volontairement, à
 * la différence d'une configuration réellement requise (voir {@code myfamilybudget.mail}).</p>
 */
@Component
@ConditionalOnProperty(name = "myfamilybudget.deployment.mode", havingValue = "MULTI_USER")
public class AdminBootstrapRunner implements ApplicationRunner {

    private static final Logger LOG = LoggerFactory.getLogger(AdminBootstrapRunner.class);

    private final IdentityUserRepositoryPort users;
    private final SecurityAuditService auditService;
    private final String adminEmail;

    public AdminBootstrapRunner(IdentityUserRepositoryPort users,
                                SecurityAuditService auditService,
                                @Value("${myfamilybudget.security.admin-email:}") String adminEmail) {
        this.users = users;
        this.auditService = auditService;
        this.adminEmail = adminEmail;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (adminEmail == null || adminEmail.isBlank()) {
            return;
        }
        try {
            promote(adminEmail);
        } catch (RuntimeException e) {
            // Ne fait jamais échouer le démarrage pour une adresse mal formée ou un souci de
            // persistance ponctuel : la promotion sera retentée au prochain démarrage.
            LOG.error("Échec de la promotion ADMIN via myfamilybudget.security.admin-email : {}",
                    e.getMessage(), e);
        }
    }

    private void promote(String email) {
        Optional<IdentityUser> candidate = users.findByEmail(new EmailAddress(email));
        if (candidate.isEmpty()) {
            LOG.info("myfamilybudget.security.admin-email renseigné ({}) mais aucun compte correspondant : "
                    + "promotion différée au prochain démarrage suivant son inscription.", email);
            return;
        }
        IdentityUser user = candidate.get();
        if (user.role() == UserRole.ADMIN) {
            return;
        }
        users.save(new IdentityUser(user.id(), user.email(), user.emailVerified(), user.passwordHash(),
                user.createdAt(), user.lastAuthenticatedAt(), UserRole.ADMIN));
        auditService.record(user.id(), SecurityEventType.ROLE_CHANGED, "USER -> ADMIN (bootstrap de démarrage)");
        LOG.warn("Utilisateur {} promu ADMIN via myfamilybudget.security.admin-email.", user.id());
    }
}
