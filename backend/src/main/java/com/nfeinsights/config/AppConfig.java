package com.nfeinsights.config;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class AppConfig {

    /** Relógio injetável: os testes e o gerador de exemplos dependem de datas previsíveis. */
    @Bean
    Clock clock() {
        return Clock.systemDefaultZone();
    }
}
