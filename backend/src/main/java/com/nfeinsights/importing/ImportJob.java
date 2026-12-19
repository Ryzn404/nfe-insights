package com.nfeinsights.importing;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/**
 * Uma importação. Os contadores são atualizados no banco a cada arquivo processado, e o frontend os lê por polling.
 */
@Entity
@Table(name = "import_job")
public class ImportJob {

    @Id
    private UUID id;

    @Enumerated(EnumType.STRING)
    private ImportOrigin origin;

    @Enumerated(EnumType.STRING)
    private ImportStatus status;

    private int totalFiles;
    private int processedFiles;
    private int importedCount;
    private int duplicateCount;
    private int invalidCount;
    private Instant createdAt;
    private Instant startedAt;
    private Instant finishedAt;
    private String failureMessage;

    protected ImportJob() {}

    public static ImportJob queued(ImportOrigin origin, int totalFiles, Instant now) {
        ImportJob job = new ImportJob();
        job.id = UUID.randomUUID();
        job.origin = origin;
        job.status = ImportStatus.QUEUED;
        job.totalFiles = totalFiles;
        job.createdAt = now;
        return job;
    }

    public UUID getId() {
        return id;
    }

    public ImportOrigin getOrigin() {
        return origin;
    }

    public ImportStatus getStatus() {
        return status;
    }

    public int getTotalFiles() {
        return totalFiles;
    }

    public int getProcessedFiles() {
        return processedFiles;
    }

    public int getImportedCount() {
        return importedCount;
    }

    public int getDuplicateCount() {
        return duplicateCount;
    }

    public int getInvalidCount() {
        return invalidCount;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public Instant getFinishedAt() {
        return finishedAt;
    }

    public String getFailureMessage() {
        return failureMessage;
    }
}
