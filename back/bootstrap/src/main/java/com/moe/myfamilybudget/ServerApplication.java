package com.moe.myfamilybudget;

import com.moe.myfamilybudget.config.DotEnvLoader;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.builder.SpringApplicationBuilder;

@SpringBootApplication
public class ServerApplication {

    public static void main(String[] args) {
        // Distribution portable (pas de Docker Compose pour peupler
        // l'environnement) : complete les variables manquantes depuis
        // ./.env avant que Spring ne resolve ses ${...}. Sans effet en
        // Docker, ou ce fichier n'existe pas dans le conteneur.
        DotEnvLoader.applyIfPresent();

        new SpringApplicationBuilder(ServerApplication.class)
                .headless(false)
                .run(args);
    }
}
