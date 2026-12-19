package com.nfeinsights.importing;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.unit.DataSize;

/** Limites por importação ({@code app.import.*}). */
@ConfigurationProperties("app.import")
public record ImportProperties(int maxFiles, DataSize maxFileBytes) {}
