package com.moe.myfamilybudget.config;

import java.time.Clock;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Horloge applicative partagée par les cas d'usage dont les calculs dépendent de la date du jour
 * (Trésorerie, Overview, ...), afin qu'elle reste substituable en test.
 *
 * <p>Avant ce câblage, ces cas d'usage appelaient directement {@code LocalDate.now()} : le résultat
 * de certains calculs (croissance annuelle des lignes budgétaires, année de référence de l'aperçu)
 * changeait alors silencieusement au passage d'une année, ce qui rendait les tests qui figent des
 * montants attendus fragiles au jour d'exécution. Le bean est inconditionnel (contrairement à
 * {@code identityClock} de {@link MultiUserIdentityConfig}, réservé au mode {@code MULTI_USER}) afin
 * d'être disponible quel que soit le mode de déploiement ; le nom {@code applicationClock} du
 * paramètre des constructeurs qui le consomment désambiguïse l'injection Spring lorsque les deux
 * horloges coexistent dans le contexte.
 */
@Configuration(proxyBeanMethods = false)
public class ApplicationClockConfig {

    @Bean
    public Clock applicationClock() {
        return Clock.systemDefaultZone();
    }
}
