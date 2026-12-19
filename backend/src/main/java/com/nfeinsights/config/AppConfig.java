package com.nfeinsights.config;

import java.time.Clock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
class AppConfig {

    /** Relógio injetável: os testes e o gerador de exemplos dependem de datas previsíveis. */
    @Bean
    Clock clock() {
        return Clock.systemDefaultZone();
    }

    /** O frontend Next.js roda em outra origem; {@code app.cors.allowed-origins} aceita lista separada por vírgula. */
    @Bean
    WebMvcConfigurer corsConfigurer(@Value("${app.cors.allowed-origins}") String[] allowedOrigins) {
        return new WebMvcConfigurer() {
            @Override
            public void addCorsMappings(CorsRegistry registry) {
                registry.addMapping("/api/**")
                        .allowedOrigins(allowedOrigins)
                        .allowedMethods("GET", "POST", "DELETE")
                        .exposedHeaders("Location", "Content-Disposition");
            }
        };
    }
}
