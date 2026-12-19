package com.nfeinsights.importing;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import java.util.UUID;

/** Linha do relatório de importação: o que aconteceu com um arquivo e por quê. */
@Entity
@Table(name = "import_file_result")
public class ImportFileResult {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "import_file_result_seq")
    @SequenceGenerator(name = "import_file_result_seq", allocationSize = 50)
    private Long id;

    private UUID jobId;
    private int fileIndex;
    private String fileName;

    @Enumerated(EnumType.STRING)
    private FileOutcome outcome;

    private String message;
    private String accessKey;
    private Long invoiceId;

    protected ImportFileResult() {}

    public ImportFileResult(
            UUID jobId,
            int fileIndex,
            String fileName,
            FileOutcome outcome,
            String message,
            String accessKey,
            Long invoiceId) {
        this.jobId = jobId;
        this.fileIndex = fileIndex;
        this.fileName = fileName;
        this.outcome = outcome;
        this.message = message;
        this.accessKey = accessKey;
        this.invoiceId = invoiceId;
    }

    public Long getId() {
        return id;
    }

    public UUID getJobId() {
        return jobId;
    }

    public int getFileIndex() {
        return fileIndex;
    }

    public String getFileName() {
        return fileName;
    }

    public FileOutcome getOutcome() {
        return outcome;
    }

    public String getMessage() {
        return message;
    }

    public String getAccessKey() {
        return accessKey;
    }

    public Long getInvoiceId() {
        return invoiceId;
    }
}
