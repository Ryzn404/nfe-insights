package com.nfeinsights.importing;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ImportServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-21T12:00:00Z");

    @TempDir
    Path temp;

    @Test
    void deletesOnlyOldFoldersOfInterruptedImports() throws IOException {
        Path abandoned = folder("nfe-import-antiga", Duration.ofHours(2));
        Path inUse = folder("nfe-import-em-uso", Duration.ofMinutes(5));
        Path unrelated = folder("outro-programa", Duration.ofHours(2));

        ImportService.deleteOldUploads(temp, NOW.minus(Duration.ofHours(1)));

        assertThat(abandoned).doesNotExist();
        assertThat(inUse).as("pode ser de outra instância").isDirectoryContaining("glob:**0.upload");
        assertThat(unrelated).isDirectoryContaining("glob:**0.upload");
    }

    @Test
    void aFolderThatCannotBeDeletedDoesNotKeepTheOthers() throws IOException {
        Path stuck = folder("nfe-import-1-presa", Duration.ofHours(2));
        Path abandoned = folder("nfe-import-2-antiga", Duration.ofHours(2));

        // No Windows o arquivo aberto impede a exclusão; no Linux, a falta de permissão na pasta.
        try (InputStream open = new FileInputStream(stuck.resolve("0.upload").toFile())) {
            stuck.toFile().setWritable(false);
            ImportService.deleteOldUploads(temp, NOW.minus(Duration.ofHours(1)));
        } finally {
            stuck.toFile().setWritable(true);
        }

        assertThat(abandoned).doesNotExist();
    }

    private Path folder(String name, Duration age) throws IOException {
        Path folder = Files.createDirectory(temp.resolve(name));
        Files.writeString(folder.resolve("0.upload"), "<NFe/>");
        return Files.setLastModifiedTime(folder, FileTime.from(NOW.minus(age)));
    }
}
