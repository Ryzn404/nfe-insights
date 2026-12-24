package com.nfeinsights.importing;

import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Iterator;
import java.util.List;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipFile;

/**
 * Entradas de um ZIP salvo em disco. Ignora pastas, metadados do macOS ({@code __MACOSX/}) e arquivos ocultos. Cada
 * entrada é lida com limite de bytes, o que protege contra zip bomb.
 */
public final class ZipImportSource implements ImportSource {

    /** O compactador do Windows em português grava os nomes na página de código 850, sem a flag UTF-8. */
    private static final Charset LEGACY_ZIP_CHARSET = Charset.forName("IBM850");

    private static final String CORRUPTED = "Arquivo corrompido dentro do ZIP";

    private final ZipFile zip;
    private final String displayName;
    private final long maxEntryBytes;
    private final List<? extends ZipEntry> entries;

    private ZipImportSource(ZipFile zip, String displayName, long maxEntryBytes, int maxFiles) {
        this.zip = zip;
        this.displayName = displayName;
        this.maxEntryBytes = maxEntryBytes;
        this.entries = zip.stream()
                .filter(ZipImportSource::isRegularFile)
                .limit(maxFiles + 1L)
                .toList();
    }

    /**
     * Abre o ZIP e lista até {@code maxFiles + 1} arquivos: o bastante para quem chama recusar o envio, sem guardar na
     * memória as centenas de milhares de entradas vazias que cabem em 50 MB.
     */
    public static ZipImportSource open(Path path, String displayName, long maxEntryBytes, int maxFiles)
            throws IOException {
        ZipFile zip;
        try {
            zip = openZip(path);
        } catch (ZipException e) {
            throw new ZipException("Não foi possível abrir " + displayName + ": " + reason(e));
        }
        return new ZipImportSource(zip, displayName, maxEntryBytes, maxFiles);
    }

    private static String reason(ZipException e) {
        String cause = e.getMessage() == null ? "" : e.getMessage();
        if (cause.contains("encrypted")) {
            return "ZIP com senha não é aceito";
        }
        if (cause.contains("compression method")) {
            return "compactação não suportada, use o método Deflate";
        }
        return "arquivo ZIP inválido ou corrompido";
    }

    private static ZipFile openZip(Path path) throws IOException {
        try {
            return new ZipFile(path.toFile(), StandardCharsets.UTF_8);
        } catch (ZipException e) {
            // O JDK recusa o ZIP inteiro se um nome não for UTF-8. Um ZIP corrompido falha de novo aqui.
            return new ZipFile(path.toFile(), LEGACY_ZIP_CHARSET);
        }
    }

    private static boolean isRegularFile(ZipEntry entry) {
        // Compactadores antigos do Windows separam as pastas com a barra invertida, que o ZipEntry não reconhece.
        String name = entry.getName().replace('\\', '/');
        String baseName = name.substring(name.lastIndexOf('/') + 1);
        return !name.endsWith("/") && !name.startsWith("__MACOSX/") && !baseName.startsWith(".");
    }

    @Override
    public int size() {
        return entries.size();
    }

    @Override
    public Iterator<ImportFile> iterator() {
        return entries.stream()
                .map(entry -> new ImportFile(displayName + "/" + entry.getName(), () -> read(entry)))
                .iterator();
    }

    private byte[] read(ZipEntry entry) throws IOException {
        try (InputStream in = zip.getInputStream(entry)) {
            byte[] content = in.readNBytes(Math.toIntExact(maxEntryBytes + 1));
            if (content.length > maxEntryBytes) {
                throw new InvalidFileException("Arquivo maior que " + Sizes.describe(maxEntryBytes));
            }
            // O ZipFile não confere o CRC: sem isto, um valor alterado no arquivo entraria no painel sem aviso.
            CRC32 crc = new CRC32();
            crc.update(content);
            if (crc.getValue() != entry.getCrc()) {
                throw new InvalidFileException(CORRUPTED);
            }
            return content;
        } catch (ZipException | EOFException e) {
            throw new InvalidFileException(CORRUPTED);
        }
    }

    @Override
    public void close() throws IOException {
        zip.close();
    }
}
