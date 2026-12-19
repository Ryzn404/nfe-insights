package com.nfeinsights.importing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ZipImportSourceTest {

    private static final long LIMIT = 1024;

    @TempDir
    Path dir;

    @Test
    void zipSkipsFoldersAndMacJunk() throws IOException {
        Path zip = zip(Map.of(
                "notas/", "",
                "notas/a.xml", "<NFe/>",
                "__MACOSX/notas/._a.xml", "lixo",
                "notas/.DS_Store", "lixo",
                "notas/danfe.pdf", "%PDF"));

        try (ZipImportSource source = ZipImportSource.open(zip, "notas.zip", LIMIT)) {
            assertThat(source.size()).isEqualTo(2);
            assertThat(names(source)).containsExactlyInAnyOrder("notas.zip/notas/a.xml", "notas.zip/notas/danfe.pdf");
        }
    }

    @Test
    void readsEntryContent() throws IOException {
        Path zip = zip(Map.of("a.xml", "<NFe/>"));

        try (ZipImportSource source = ZipImportSource.open(zip, "notas.zip", LIMIT)) {
            ImportFile file = source.iterator().next();
            assertThat(new String(file.content().read(), StandardCharsets.UTF_8))
                    .isEqualTo("<NFe/>");
        }
    }

    @Test
    void oversizedEntryIsInvalid() throws IOException {
        Path zip = zip(Map.of("grande.xml", "x".repeat((int) LIMIT + 1)));

        try (ZipImportSource source = ZipImportSource.open(zip, "notas.zip", LIMIT)) {
            ImportFile file = source.iterator().next();
            assertThatThrownBy(() -> file.content().read())
                    .isInstanceOf(InvalidFileException.class)
                    .hasMessageContaining("maior que");
        }
    }

    @Test
    void corruptedZipFailsToOpen() throws IOException {
        Path notZip = Files.writeString(dir.resolve("quebrado.zip"), "isto não é um zip");

        assertThatThrownBy(() -> ZipImportSource.open(notZip, "quebrado.zip", LIMIT))
                .isInstanceOf(IOException.class);
    }

    private Path zip(Map<String, String> entries) throws IOException {
        Path zip = dir.resolve("notas.zip");
        try (OutputStream out = Files.newOutputStream(zip);
                ZipOutputStream zipOut = new ZipOutputStream(out)) {
            for (Map.Entry<String, String> entry : new LinkedHashMap<>(entries).entrySet()) {
                zipOut.putNextEntry(new ZipEntry(entry.getKey()));
                zipOut.write(entry.getValue().getBytes(StandardCharsets.UTF_8));
                zipOut.closeEntry();
            }
        }
        return zip;
    }

    private static List<String> names(ImportSource source) {
        List<String> names = new ArrayList<>();
        source.forEach(file -> names.add(file.name()));
        return names;
    }
}
