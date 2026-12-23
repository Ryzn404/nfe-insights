package com.nfeinsights.importing;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

/** Atualizações pontuais em vez de carregar e salvar o job: evita perder incrementos e mantém cada passo curto. */
public interface ImportJobRepository extends JpaRepository<ImportJob, UUID> {

    Optional<ImportJob> findFirstByStatusInOrderByCreatedAtDesc(Collection<ImportStatus> statuses);

    /** A importação mais recente entre as que ainda não acabaram: até lá, o painel e a lista só têm parte das notas. */
    default Optional<UUID> running() {
        return findFirstByStatusInOrderByCreatedAtDesc(List.of(ImportStatus.QUEUED, ImportStatus.RUNNING))
                .map(ImportJob::getId);
    }

    @Transactional
    @Modifying
    @Query("update ImportJob j set j.status = :status, j.startedAt = :now where j.id = :id")
    int markStarted(UUID id, ImportStatus status, Instant now);

    @Transactional
    @Modifying
    @Query("""
            update ImportJob j set j.processedFiles = j.processedFiles + 1,
                j.importedCount = j.importedCount + :imported,
                j.duplicateCount = j.duplicateCount + :duplicate,
                j.invalidCount = j.invalidCount + :invalid
            where j.id = :id""")
    int countProcessedFile(UUID id, int imported, int duplicate, int invalid);

    @Transactional
    @Modifying
    @Query(
            "update ImportJob j set j.status = :status, j.finishedAt = :now, j.failureMessage = :message where j.id = :id")
    int markFinished(UUID id, ImportStatus status, Instant now, String message);

    @Transactional
    @Modifying
    @Query("""
            update ImportJob j set j.status = :failed, j.finishedAt = :now, j.failureMessage = :message
            where j.status in :unfinished""")
    int failUnfinished(ImportStatus failed, Collection<ImportStatus> unfinished, Instant now, String message);
}
