package com.akshay.trainerkit;

import org.springframework.boot.web.server.MimeMappings;
import org.springframework.boot.web.server.WebServerFactoryCustomizer;
import org.springframework.boot.web.servlet.server.ConfigurableServletWebServerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Web server settings.
 *
 * <p>The embedded server does not know the {@code .webmanifest} extension of the PWA manifest
 * and would send it as {@code application/octet-stream}. Browsers want
 * {@code application/manifest+json}, so we add that one mapping to the default list.
 * (GitHub Pages already sends the right type; this is only for running with Spring Boot.)
 */
@Configuration
public class WebConfig {

    @Bean
    public WebServerFactoryCustomizer<ConfigurableServletWebServerFactory> pwaMimeTypes() {
        return factory -> {
            MimeMappings mappings = new MimeMappings(MimeMappings.DEFAULT);
            mappings.add("webmanifest", "application/manifest+json");
            factory.setMimeMappings(mappings);
        };
    }
}
