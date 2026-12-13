package com.moe.myfamilybudget.config;

import org.apache.catalina.connector.Connector;
import org.apache.coyote.http11.Http11NioProtocol;
import org.apache.tomcat.util.net.SSLHostConfig;
import org.apache.tomcat.util.net.SSLHostConfigCertificate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.web.embedded.tomcat.TomcatServletWebServerFactory;
import org.springframework.boot.web.server.WebServerFactoryCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.nio.file.Path;

/**
 * Ajoute un connecteur Tomcat HTTPS secondaire (port 8443 par défaut) pour
 * recevoir le callback bancaire Enable Banking ({@code https://localhost:8443/...})
 * tout en conservant le serveur principal en HTTP sur le port 8080.
 */
@Configuration
@ConditionalOnProperty(name = "myfamilybudget.enable-banking.https-callback-enabled", havingValue = "true", matchIfMissing = true)
public class EnableBankingHttpsCallbackConfig {

    private static final Logger log = LoggerFactory.getLogger(EnableBankingHttpsCallbackConfig.class);

    @Bean
    public WebServerFactoryCustomizer<TomcatServletWebServerFactory> enableBankingHttpsConnectorCustomizer(
            @Value("${myfamilybudget.enable-banking.https-callback-port:8443}") int httpsPort) {
        return factory -> {
            if (httpsPort <= 0) {
                return;
            }
            Path keystorePath = LocalTlsBootstrap.ensureKeystore();
            Connector connector = new Connector(TomcatServletWebServerFactory.DEFAULT_PROTOCOL);
            connector.setScheme("https");
            connector.setSecure(true);
            connector.setPort(httpsPort);

            Http11NioProtocol protocol = (Http11NioProtocol) connector.getProtocolHandler();
            protocol.setSSLEnabled(true);

            SSLHostConfig sslHostConfig = new SSLHostConfig();
            SSLHostConfigCertificate cert = new SSLHostConfigCertificate(
                    sslHostConfig, SSLHostConfigCertificate.Type.RSA);
            cert.setCertificateKeystoreFile(keystorePath.toAbsolutePath().toString());
            cert.setCertificateKeystorePassword(LocalTlsBootstrap.KEYSTORE_PASSWORD);
            cert.setCertificateKeystoreType("PKCS12");
            cert.setCertificateKeyAlias(LocalTlsBootstrap.KEY_ALIAS);
            sslHostConfig.addCertificate(cert);
            connector.addSslHostConfig(sslHostConfig);

            factory.addAdditionalTomcatConnectors(connector);
            log.info("Connecteur HTTPS local Enable Banking actif sur le port {} (keystore {})",
                    httpsPort, keystorePath);
        };
    }
}
