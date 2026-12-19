package com.nfeinsights.importing;

import java.time.Instant;
import java.util.UUID;

public record ImportJobResponse(
        UUID id,
        ImportStatus status,
        ImportOrigin origin,
        int totalFiles,
        int processedFiles,
        int importedCount,
        int duplicateCount,
        int invalidCount,
        Instant createdAt,
        Instant startedAt,
        Instant finishedAt,
        String failureMessage) {

    public static ImportJobResponse from(ImportJob job) {
        return new ImportJobResponse(
                job.getId(),
                job.getStatus(),
                job.getOrigin(),
                job.getTotalFiles(),
                job.getProcessedFiles(),
                job.getImportedCount(),
                job.getDuplicateCount(),
                job.getInvalidCount(),
                job.getCreatedAt(),
                job.getStartedAt(),
                job.getFinishedAt(),
                job.getFailureMessage());
    }
}
