package com.nfeinsights.importing;

import java.time.Clock;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Processa um job do começo ao fim, um arquivo por vez. Quem chama decide em qual thread (virtual) isso roda. */
@Component
public class ImportProcessor {

    private static final Logger log = LoggerFactory.getLogger(ImportProcessor.class);

    private final FileImporter fileImporter;
    private final ImportJobRepository jobs;
    private final Clock clock;

    ImportProcessor(FileImporter fileImporter, ImportJobRepository jobs, Clock clock) {
        this.fileImporter = fileImporter;
        this.jobs = jobs;
        this.clock = clock;
    }

    public void process(UUID jobId, ImportSource source) {
        try (source) {
            jobs.markStarted(jobId, ImportStatus.RUNNING, clock.instant());
            int index = 0;
            for (ImportFile file : source) {
                fileImporter.importFile(jobId, index++, file);
            }
            jobs.markFinished(jobId, ImportStatus.COMPLETED, clock.instant(), null);
        } catch (Exception e) {
            log.error("Importação {} falhou", jobId, e);
            jobs.markFinished(jobId, ImportStatus.FAILED, clock.instant(), "Falha inesperada: " + e.getMessage());
        }
    }
}
