package com.nfeinsights.importing;

import static org.assertj.core.api.Assertions.assertThat;

import com.nfeinsights.invoice.InvoiceRepository;
import com.nfeinsights.support.IntegrationTest;
import com.nfeinsights.support.TestInvoices;
import java.io.Closeable;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;
import java.util.function.Supplier;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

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

    @Autowired
    private TransactionTemplate transaction;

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

    @Test
    void anUnexpectedFailureInOneFileDoesNotStopTheBatch() {
        ImportJob job = run(
                file("1.xml", fixtureBytes("nfeproc-lucro-real.xml")),
                new ImportFile("quebra.xml", () -> {
                    throw new IllegalStateException("leitura falhou");
                }),
                new ImportFile("profundo.xml", () -> {
                    throw new StackOverflowError();
                }),
                file("2.xml", fixtureBytes("nfe-sem-proc-simples.xml")));

        assertThat(job.getStatus()).isEqualTo(ImportStatus.COMPLETED);
        List<ImportFileResult> report = results.findByJobIdOrderByFileIndex(job.getId());
        assertThat(report)
                .extracting(ImportFileResult::getOutcome)
                .containsExactly(FileOutcome.IMPORTED, FileOutcome.INVALID, FileOutcome.INVALID, FileOutcome.IMPORTED);
        assertThat(report.get(1).getFileName()).isEqualTo("quebra.xml");
        assertThat(report.get(1).getMessage()).contains("inesperado");
    }

    @Test
    void fileNamesLoseControlCharacters() {
        ImportJob job = run(file("nota\u0000\n.xml", fixtureBytes("nfeproc-lucro-real.xml")));

        assertThat(results.findByJobIdOrderByFileIndex(job.getId()))
                .extracting(ImportFileResult::getFileName)
                .containsExactly("nota.xml");
    }

    @Test
    void aJobAlwaysLeavesRunning() {
        ImportJob job = jobs.save(ImportJob.queued(ImportOrigin.UPLOAD, 1, Instant.now()));

        processor.process(
                job.getId(),
                source(
                        () -> {
                            throw new IllegalStateException("x".repeat(5_000));
                        },
                        () -> {}));

        ImportJob finished = jobs.findById(job.getId()).orElseThrow();
        assertThat(finished.getStatus()).isEqualTo(ImportStatus.FAILED);
        assertThat(finished.getFailureMessage()).hasSizeLessThanOrEqualTo(1000);
    }

    @Test
    void cleanupFailureKeepsACompletedJob() {
        ImportJob job = jobs.save(ImportJob.queued(ImportOrigin.UPLOAD, 1, Instant.now()));
        List<ImportFile> files = List.of(file("1.xml", fixtureBytes("nfeproc-lucro-real.xml")));

        processor.process(job.getId(), source(files::iterator, () -> {
            throw new IOException("pasta em uso");
        }));

        assertThat(jobs.findById(job.getId()).orElseThrow().getStatus()).isEqualTo(ImportStatus.COMPLETED);
    }

    @RepeatedTest(5)
    void sameFileInTwoConcurrentJobsIsImportedOnce() throws Exception {
        byte[] xml = fixtureBytes("nfeproc-lucro-real.xml");
        CyclicBarrier together = new CyclicBarrier(2);
        ImportFile file = new ImportFile("nota.xml", () -> {
            try {
                together.await(10, TimeUnit.SECONDS);
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
            return xml;
        });

        List<Future<ImportJob>> running;
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            running = List.of(executor.submit(() -> run(file)), executor.submit(() -> run(file)));
        }

        List<FileOutcome> outcomes = new ArrayList<>();
        for (Future<ImportJob> job : running) {
            assertThat(job.get().getStatus()).isEqualTo(ImportStatus.COMPLETED);
            outcomes.add(results.findByJobIdOrderByFileIndex(job.get().getId())
                    .getFirst()
                    .getOutcome());
        }
        assertThat(outcomes).containsExactlyInAnyOrder(FileOutcome.IMPORTED, FileOutcome.DUPLICATE);
        assertThat(invoices.count()).isEqualTo(1);
    }

    @Test
    void aLongLockOnTheSameKeyDoesNotStopTheBatch() throws Exception {
        CountDownLatch inserted = new CountDownLatch(1);
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            Future<?> slowTransaction = executor.submit(() -> transaction.executeWithoutResult(status -> {
                TestInvoices.invoice()
                        .accessKey(LUCRO_REAL_KEY)
                        .item("A", "11111111", "5102", 1000)
                        .save(invoices);
                invoices.flush(); // sem isto o insert, e a trava, só viriam no commit
                inserted.countDown();
                LockSupport.parkNanos(Duration.ofSeconds(3).toNanos()); // mais do que o H2 espera pela trava
            }));
            assertThat(inserted.await(10, TimeUnit.SECONDS)).isTrue();

            ImportJob job = run(
                    file("1.xml", fixtureBytes("nfeproc-lucro-real.xml")),
                    file("2.xml", fixtureBytes("nfe-sem-proc-simples.xml")));

            slowTransaction.get();
            assertThat(job.getStatus()).isEqualTo(ImportStatus.COMPLETED);
            List<ImportFileResult> report = results.findByJobIdOrderByFileIndex(job.getId());
            // O H2 desiste da trava (inválida); o PostgreSQL espera o commit e encontra a nota (duplicada).
            assertThat(report.get(0).getOutcome()).isIn(FileOutcome.INVALID, FileOutcome.DUPLICATE);
            assertThat(report.get(1).getOutcome()).isEqualTo(FileOutcome.IMPORTED);
        }
    }

    private static ImportSource source(Supplier<Iterator<ImportFile>> files, Closeable cleanup) {
        return new ImportSource() {
            @Override
            public int size() {
                return 1;
            }

            @Override
            public Iterator<ImportFile> iterator() {
                return files.get();
            }

            @Override
            public void close() throws IOException {
                cleanup.close();
            }
        };
    }
}
