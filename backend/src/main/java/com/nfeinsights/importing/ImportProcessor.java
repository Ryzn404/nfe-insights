package com.nfeinsights.importing;

import java.io.IOException;
import java.time.Clock;
import java.util.Objects;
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
        ImportStatus status = ImportStatus.COMPLETED;
        String failure = null;
        try {
            jobs.markStarted(jobId, ImportStatus.RUNNING, clock.instant());
            int index = 0;
            for (ImportFile file : source) {
                fileImporter.importFile(jobId, index++, file);
            }
        } catch (Throwable e) {
            // Inclui Error: um job preso em RUNNING manteria o polling e bloquearia "Apagar todos os dados".
            log.error("Importação {} falhou", jobId, e);
            status = ImportStatus.FAILED;
            failure = FileImporter.truncate(
                    "Falha inesperada: " + Objects.requireNonNullElse(e.getMessage(), e.toString()),
                    FileImporter.MAX_MESSAGE_LENGTH);
        }
        closeQuietly(jobId, source);
        jobs.markFinished(jobId, status, clock.instant(), failure);
    }

    /** As notas já estão gravadas: uma pasta temporária que sobrou não muda o resultado do job. */
    private static void closeQuietly(UUID jobId, ImportSource source) {
        try {
            source.close();
        } catch (IOException | RuntimeException e) {
            log.warn("Não foi possível apagar os arquivos temporários da importação {}", jobId, e);
        }
    }
}
