package com.nfeinsights.importing;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.DirectoryIteratorException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.text.NumberFormat;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.locks.ReentrantLock;
import java.util.zip.ZipException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.task.TaskExecutor;
import org.springframework.stereotype.Service;
import org.springframework.util.FileSystemUtils;
import org.springframework.web.multipart.MultipartFile;

/**
 * Cria jobs de importação e os entrega ao executor da aplicação, que usa virtual threads
 * ({@code spring.threads.virtual.enabled=true}). A requisição HTTP termina logo, com 202 Accepted.
 */
@Service
public class ImportService {

    private static final NumberFormat COUNT = NumberFormat.getIntegerInstance(Locale.forLanguageTag("pt-BR"));

    private static final Logger log = LoggerFactory.getLogger(ImportService.class);

    private static final String TEMP_PREFIX = "nfe-import-";

    /** Nenhuma importação dura tanto: 2.000 arquivos levam segundos. */
    private static final Duration ABANDONED_AFTER = Duration.ofHours(1);

    private final ImportJobRepository jobs;
    private final ImportProcessor processor;
    private final TaskExecutor executor;
    private final ImportProperties properties;
    private final Clock clock;

    /** Criar uma importação e apagar tudo acontecem um de cada vez. Vale para uma instância só, como o app roda. */
    private final ReentrantLock creationOrDeletion = new ReentrantLock();

    ImportService(
            ImportJobRepository jobs,
            ImportProcessor processor,
            @Qualifier("applicationTaskExecutor") TaskExecutor executor,
            ImportProperties properties,
            Clock clock) {
        this.jobs = jobs;
        this.processor = processor;
        this.executor = executor;
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * Copia os arquivos para uma pasta temporária (o multipart deixa de existir quando a requisição termina), confere
     * o limite de arquivos e inicia o job. A pasta é apagada quando o processamento acaba.
     */
    public ImportJob startUpload(List<MultipartFile> files) {
        if (files == null || files.isEmpty()) {
            throw new ImportRejectedException("Nenhum arquivo enviado.");
        }
        TemporaryUpload upload = new TemporaryUpload(createTempDirectory());
        try {
            long maxFileBytes = properties.maxFileBytes().toBytes();
            for (int i = 0; i < files.size(); i++) {
                MultipartFile file = files.get(i);
                String name = displayName(file.getOriginalFilename(), i);
                Path target = upload.dir.resolve(i + ".upload");
                file.transferTo(target);
                upload.sources.add(
                        name.toLowerCase(Locale.ROOT).endsWith(".zip")
                                ? openZip(target, name, maxFileBytes, properties.maxFiles())
                                : new FileImportSource(target, name, maxFileBytes));
            }
            int total = upload.size();
            if (total == 0) {
                throw new ImportRejectedException("Nenhum arquivo encontrado no envio.");
            }
            if (total > properties.maxFiles()) {
                throw new ImportRejectedException("O envio tem arquivos demais: o limite é "
                        + COUNT.format(properties.maxFiles()) + " por importação.");
            }
            return start(ImportOrigin.UPLOAD, upload);
        } catch (IOException e) {
            upload.closeQuietly();
            throw new UncheckedIOException(e);
        } catch (RuntimeException e) {
            upload.closeQuietly();
            throw e;
        }
    }

    public ImportJob start(ImportOrigin origin, ImportSource source) {
        ImportJob job;
        creationOrDeletion.lock();
        try {
            job = jobs.save(ImportJob.queued(origin, source.size(), clock.instant()));
        } finally {
            creationOrDeletion.unlock();
        }
        executor.execute(() -> processor.process(job.getId(), source));
        return job;
    }

    /**
     * Executa {@code deletion} se não houver importação em andamento, e devolve se executou. Uma importação pedida
     * nesse meio tempo espera: as notas dela sumiriam depois de o relatório as contar.
     */
    public boolean deleteWhileIdle(Runnable deletion) {
        creationOrDeletion.lock();
        try {
            if (jobs.running().isPresent()) {
                return false;
            }
            deletion.run();
            return true;
        } finally {
            creationOrDeletion.unlock();
        }
    }

    /** Um job que estava rodando quando o servidor parou nunca vai terminar: marca como falho na subida. */
    @EventListener(ApplicationReadyEvent.class)
    public void failInterruptedJobs() {
        jobs.failUnfinished(
                ImportStatus.FAILED,
                List.of(ImportStatus.QUEUED, ImportStatus.RUNNING),
                clock.instant(),
                "Importação interrompida: o servidor foi reiniciado antes do fim.");
    }

    /** Apaga os uploads que um servidor interrompido deixou na pasta temporária. */
    @EventListener(ApplicationReadyEvent.class)
    public void deleteAbandonedUploads() {
        deleteOldUploads(
                Path.of(System.getProperty("java.io.tmpdir")), clock.instant().minus(ABANDONED_AFTER));
    }

    /** Só pastas antigas: uma recente pode ser de outra instância que está importando agora. */
    static void deleteOldUploads(Path tempDir, Instant before) {
        try (DirectoryStream<Path> folders = Files.newDirectoryStream(tempDir, TEMP_PREFIX + "*")) {
            for (Path folder : folders) {
                if (Files.isDirectory(folder, LinkOption.NOFOLLOW_LINKS)
                        && Files.getLastModifiedTime(folder).toInstant().isBefore(before)
                        && !FileSystemUtils.deleteRecursively(folder.toFile())) {
                    log.warn("Não foi possível apagar o upload antigo {}", folder);
                }
            }
        } catch (IOException | DirectoryIteratorException e) {
            // É só espaço em disco: não impede o servidor de subir, e a próxima subida tenta de novo.
            log.warn("Não foi possível procurar uploads antigos em {}", tempDir, e);
        }
    }

    private static ImportSource openZip(Path path, String name, long maxFileBytes, int maxFiles) throws IOException {
        try {
            return ZipImportSource.open(path, name, maxFileBytes, maxFiles);
        } catch (ZipException e) {
            throw new ImportRejectedException(e.getMessage());
        }
    }

    /** Navegadores antigos mandam o caminho completo; fica só o nome. O arquivo em disco nunca usa esse nome. */
    private static String displayName(String original, int index) {
        String name = original == null
                ? ""
                : original.substring(Math.max(original.lastIndexOf('/'), original.lastIndexOf('\\')) + 1);
        return name.isBlank() ? "arquivo-" + (index + 1) : name;
    }

    private static Path createTempDirectory() {
        try {
            return Files.createTempDirectory(TEMP_PREFIX);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Arquivos de um upload, com a pasta temporária apagada ao fechar. */
    private static final class TemporaryUpload implements ImportSource {

        private final Path dir;
        private final List<ImportSource> sources = new ArrayList<>();

        private TemporaryUpload(Path dir) {
            this.dir = dir;
        }

        @Override
        public int size() {
            return sources.stream().mapToInt(ImportSource::size).sum();
        }

        @Override
        public Iterator<ImportFile> iterator() {
            return new CompositeImportSource(sources).iterator();
        }

        @Override
        public void close() throws IOException {
            try {
                new CompositeImportSource(sources).close();
            } finally {
                FileSystemUtils.deleteRecursively(dir);
            }
        }

        void closeQuietly() {
            try {
                close();
            } catch (IOException ignored) {
                // nada a fazer: é só limpeza de arquivos temporários
            }
        }
    }
}
