package com.nfeinsights.importing;

import static org.assertj.core.api.Assertions.assertThat;

import com.nfeinsights.invoice.InvoiceRepository;
import com.nfeinsights.support.IntegrationTest;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class ImportProcessorTest extends IntegrationTest {

    private static final String LUCRO_REAL_KEY = "35260334765120000100550010000001231123456788";

    @Autowired
    private ImportProcessor processor;

    @Autowired
    private ImportJobRepository jobs;

    @Autowired
    private ImportFileResultRepository results;

    @Autowired
    private InvoiceRepository invoices;

    @Test
    void importsValidAndReportsInvalidWithReason() {
        ImportJob job = run(
                file("nota.xml", fixtureBytes("nfeproc-lucro-real.xml")),
                file("quebrado.xml", "<nfeProc><NFe>".getBytes(StandardCharsets.UTF_8)),
                file("danfe.pdf", "%PDF-1.7".getBytes(StandardCharsets.UTF_8)));

        assertThat(job.getStatus()).isEqualTo(ImportStatus.COMPLETED);
        assertThat(job.getImportedCount()).isEqualTo(1);
        assertThat(job.getInvalidCount()).isEqualTo(2);
        List<ImportFileResult> report = results.findByJobIdOrderByFileIndex(job.getId());
        assertThat(report)
                .extracting(ImportFileResult::getFileName, ImportFileResult::getOutcome)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple("nota.xml", FileOutcome.IMPORTED),
                        org.assertj.core.groups.Tuple.tuple("quebrado.xml", FileOutcome.INVALID),
                        org.assertj.core.groups.Tuple.tuple("danfe.pdf", FileOutcome.INVALID));
        assertThat(report.get(0).getAccessKey()).isEqualTo(LUCRO_REAL_KEY);
        assertThat(report.get(0).getInvoiceId()).isNotNull();
        assertThat(report.get(1).getMessage()).contains("XML malformado");
        assertThat(report.get(2).getMessage()).contains("não é .xml");
        assertThat(invoices.existsByAccessKey(LUCRO_REAL_KEY)).isTrue();
    }

    @Test
    void importsSameKeyTwiceInOneJobAsDuplicate() {
        byte[] xml = fixtureBytes("nfeproc-lucro-real.xml");

        ImportJob job = run(file("a/nota.xml", xml), file("b/nota.xml", xml));

        assertThat(job.getImportedCount()).isEqualTo(1);
        assertThat(job.getDuplicateCount()).isEqualTo(1);
        ImportFileResult duplicate =
                results.findByJobIdOrderByFileIndex(job.getId()).get(1);
        assertThat(duplicate.getOutcome()).isEqualTo(FileOutcome.DUPLICATE);
        assertThat(duplicate.getAccessKey()).isEqualTo(LUCRO_REAL_KEY);
        assertThat(duplicate.getMessage()).contains("já importada");
        assertThat(invoices.count()).isEqualTo(1);
    }

    @Test
    void keyImportedInPreviousJobIsDuplicate() {
        run(file("nota.xml", fixtureBytes("nfeproc-lucro-real.xml")));

        ImportJob second = run(file("de-novo.xml", fixtureBytes("nfeproc-lucro-real.xml")));

        assertThat(second.getImportedCount()).isZero();
        assertThat(second.getDuplicateCount()).isEqualTo(1);
    }

    @Test
    void progressCountersMatchResults() {
        ImportJob job = run(
                file("1.xml", fixtureBytes("nfeproc-lucro-real.xml")),
                file("2.xml", fixtureBytes("nfe-sem-proc-simples.xml")),
                file("3.xml", fixtureBytes("nfe-sem-proc-simples.xml")),
                file("4.txt", new byte[0]));

        assertThat(job.getTotalFiles()).isEqualTo(4);
        assertThat(job.getProcessedFiles()).isEqualTo(4);
        assertThat(job.getImportedCount() + job.getDuplicateCount() + job.getInvalidCount())
                .isEqualTo(4);
        assertThat(job.getStartedAt()).isNotNull();
        assertThat(job.getFinishedAt()).isNotNull();
        assertThat(results.findByJobIdOrderByFileIndex(job.getId())).hasSize(4);
    }

    private ImportJob run(ImportFile... files) {
        ImportJob job = jobs.save(ImportJob.queued(ImportOrigin.UPLOAD, files.length, Instant.now()));
        processor.process(job.getId(), new InMemoryImportSource(List.of(files)));
        return jobs.findById(job.getId()).orElseThrow();
    }

    private static ImportFile file(String name, byte[] content) {
        return new ImportFile(name, () -> content);
    }
}
