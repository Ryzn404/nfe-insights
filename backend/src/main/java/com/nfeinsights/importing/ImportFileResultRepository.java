package com.nfeinsights.importing;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ImportFileResultRepository extends JpaRepository<ImportFileResult, Long> {

    List<ImportFileResult> findByJobIdOrderByFileIndex(UUID jobId);
}
