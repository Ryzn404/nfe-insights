package com.nfeinsights.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.ZoneId;
import java.util.TimeZone;
import org.junit.jupiter.api.Test;

class AppConfigTest {

    @Test
    void clockUsesBrasiliaTimeEvenOnAUtcServer() {
        TimeZone original = TimeZone.getDefault();
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
        try {
            assertThat(new AppConfig().clock().getZone()).isEqualTo(ZoneId.of("America/Sao_Paulo"));
        } finally {
            TimeZone.setDefault(original);
        }
    }
}
