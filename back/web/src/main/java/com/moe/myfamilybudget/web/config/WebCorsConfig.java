package com.moe.myfamilybudget.web.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Configuration Web MVC : CORS, redirection racine vers index.html, ressources statiques (R-90, SILO-320).
 */
@Configuration
public class WebCorsConfig implements WebMvcConfigurer {

    @Override
    public void addViewControllers(ViewControllerRegistry registry) {
        // Redirige la racine vers index.html (qui redirige vers overview.html)
        registry.addViewController("/").setViewName("forward:/index.html");
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        // Déclare les ressources statiques embarquées (HTML, CSS, JS) ainsi que les vidéos tutoriels
        registry.addResourceHandler("/**")
                .addResourceLocations(
                        "classpath:/static/",
                        "file:view/",
                        "file:scripts/videos/output/",
                        "file:view/videos/"
                );
        registry.addResourceHandler("/videos/**")
                .addResourceLocations(
                        "file:scripts/videos/output/",
                        "file:view/videos/",
                        "classpath:/static/videos/"
                );
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/**")
                .allowedOriginPatterns("*")
                .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS", "PATCH")
                .allowedHeaders("*")
                .allowCredentials(false);
    }
}
