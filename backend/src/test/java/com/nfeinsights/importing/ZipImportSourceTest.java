package com.nfeinsights.importing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.zip.CRC32;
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

        try (ZipImportSource source = ZipImportSource.open(zip, "notas.zip", LIMIT, 10)) {
            assertThat(source.size()).isEqualTo(2);
            assertThat(names(source)).containsExactlyInAnyOrder("notas.zip/notas/a.xml", "notas.zip/notas/danfe.pdf");
        }
    }

    /** Compactadores antigos do Windows usam a barra invertida, e a pasta parecia um arquivo que não é .xml. */
    @Test
    void zipSkipsFoldersWrittenWithBackslash() throws IOException {
        Path zip = zip(Map.of("notas\\", "", "notas\\a.xml", "<NFe/>", "notas\\.DS_Store", "lixo"));

        try (ZipImportSource source = ZipImportSource.open(zip, "notas.zip", LIMIT, 10)) {
            assertThat(names(source)).containsExactly("notas.zip/notas\\a.xml");
        }
    }

    @Test
    void readsEntryContent() throws IOException {
        Path zip = zip(Map.of("a.xml", "<NFe/>"));

        try (ZipImportSource source = ZipImportSource.open(zip, "notas.zip", LIMIT, 10)) {
            ImportFile file = source.iterator().next();
            assertThat(new String(file.content().read(), StandardCharsets.UTF_8))
                    .isEqualTo("<NFe/>");
        }
    }

    @Test
    void oversizedEntryIsInvalid() throws IOException {
        Path zip = zip(Map.of("grande.xml", "x".repeat((int) LIMIT + 1)));

        try (ZipImportSource source = ZipImportSource.open(zip, "notas.zip", LIMIT, 10)) {
            ImportFile file = source.iterator().next();
            assertThatThrownBy(() -> file.content().read())
                    .isInstanceOf(InvalidFileException.class)
                    .hasMessageContaining("maior que");
        }
    }

    @Test
    void corruptedZipFailsToOpen() throws IOException {
        Path notZip = Files.writeString(dir.resolve("quebrado.zip"), "isto não é um zip");

        assertThatThrownBy(() -> ZipImportSource.open(notZip, "quebrado.zip", LIMIT, 10))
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

    @Test
    void readsNamesWrittenWithoutTheUtf8Flag() throws IOException {
        // O compactador do Windows em português grava os nomes na página de código 850, sem a flag UTF-8.
        Path zip = dir.resolve("windows.zip");
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(zip), Charset.forName("IBM850"))) {
            out.putNextEntry(new ZipEntry("Notas Março/devolução não.xml"));
            out.write("<NFe/>".getBytes(StandardCharsets.UTF_8));
            out.closeEntry();
        }

        try (ZipImportSource source = ZipImportSource.open(zip, "notas.zip", LIMIT, 10)) {
            assertThat(names(source)).containsExactly("notas.zip/Notas Março/devolução não.xml");
        }
    }

    @Test
    void stopsListingRightAfterTheFileLimit() throws IOException {
        Path zip = zip(Map.of("a.xml", "", "b.xml", "", "c.xml", "", "d.xml", "", "e.xml", ""));

        try (ZipImportSource source = ZipImportSource.open(zip, "notas.zip", LIMIT, 2)) {
            assertThat(source.size())
                    .as("limite + 1 já basta para recusar o envio")
                    .isEqualTo(3);
        }
    }

    @Test
    void entryWhoseContentChangedIsInvalid() throws IOException {
        byte[] content = "<vNF>100.00</vNF>".getBytes(StandardCharsets.UTF_8);
        CRC32 crc = new CRC32();
        crc.update(content);
        ZipEntry entry = new ZipEntry("a.xml");
        entry.setMethod(ZipEntry.STORED);
        entry.setSize(content.length);
        entry.setCrc(crc.getValue());
        Path zip = dir.resolve("alterado.zip");
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(zip))) {
            out.putNextEntry(entry);
            out.write(content);
            out.closeEntry();
        }
        // Sem compressão, um byte trocado continua sendo um XML legível, só que com outro valor.
        String bytes = Files.readString(zip, StandardCharsets.ISO_8859_1);
        Files.writeString(zip, bytes.replace("100.00", "900.00"), StandardCharsets.ISO_8859_1);

        assertCorruptedEntry(zip);
    }

    @Test
    void entryWithDamagedCompressionIsInvalid() throws IOException {
        Path zip = zip(Map.of(
                "a.xml",
                new Random(1)
                        .ints(900, 'a', 'z')
                        .collect(StringBuilder::new, StringBuilder::appendCodePoint, StringBuilder::append)
                        .toString()));
        byte[] bytes = Files.readAllBytes(zip);
        Arrays.fill(bytes, 200, 260, (byte) 0);
        Files.write(zip, bytes);

        assertCorruptedEntry(zip);
    }

    private static void assertCorruptedEntry(Path zip) throws IOException {
        try (ZipImportSource source = ZipImportSource.open(zip, "notas.zip", LIMIT, 10)) {
            ImportFile file = source.iterator().next();
            assertThatThrownBy(() -> file.content().read())
                    .isInstanceOf(InvalidFileException.class)
                    .hasMessage("Arquivo corrompido dentro do ZIP");
        }
    }

    /** O 7-Zip deixa escolher LZMA, que o JDK não abre: o arquivo está bom, só não dá para ler. */
    @Test
    void zipWithUnsupportedCompressionSaysWhy() throws IOException {
        Path zip = zip(Map.of("a.xml", "<NFe/>"));
        byte[] bytes = Files.readAllBytes(zip);
        int directory = new String(bytes, StandardCharsets.ISO_8859_1).indexOf("PK\u0001\u0002");
        bytes[8] = 14;
        bytes[directory + 10] = 14;
        Files.write(zip, bytes);

        assertThatThrownBy(() -> ZipImportSource.open(zip, "notas.zip", LIMIT, 10))
                .hasMessage("Não foi possível abrir notas.zip: compactação não suportada, use o método Deflate");
    }

    @Test
    void passwordProtectedZipSaysWhy() throws IOException {
        Path zip = zip(Map.of("a.xml", "<NFe/>"));
        byte[] bytes = Files.readAllBytes(zip);
        int directory = new String(bytes, StandardCharsets.ISO_8859_1).indexOf("PK\u0001\u0002");
        bytes[6] |= 1;
        bytes[directory + 8] |= 1;
        Files.write(zip, bytes);

        assertThatThrownBy(() -> ZipImportSource.open(zip, "notas.zip", LIMIT, 10))
                .hasMessage("Não foi possível abrir notas.zip: ZIP com senha não é aceito");
    }
}
