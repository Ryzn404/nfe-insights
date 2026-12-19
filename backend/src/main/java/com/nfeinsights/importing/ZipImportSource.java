package com.nfeinsights.importing;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipFile;

/**
 * Entradas de um ZIP salvo em disco. Ignora pastas, metadados do macOS ({@code __MACOSX/}) e arquivos ocultos. Cada
 * entrada é lida com limite de bytes, o que protege contra zip bomb.
 */
public final class ZipImportSource implements ImportSource {

    /** ZIPs criados no Windows sem a flag UTF-8 costumam usar a codificação do DOS nos nomes. */
    private static final Charset LEGACY_ZIP_CHARSET = Charset.forName("IBM437");

    private final ZipFile zip;
    private final String displayName;
    private final long maxEntryBytes;
    private final List<? extends ZipEntry> entries;

    private ZipImportSource(ZipFile zip, String displayName, long maxEntryBytes) {
        this.zip = zip;
        this.displayName = displayName;
        this.maxEntryBytes = maxEntryBytes;
        this.entries = Collections.list(zip.entries()).stream()
                .filter(ZipImportSource::isRegularFile)
                .toList();
    }

    public static ZipImportSource open(Path path, String displayName, long maxEntryBytes) throws IOException {
        ZipFile zip;
        try {
            zip = new ZipFile(path.toFile(), StandardCharsets.UTF_8);
            Collections.list(zip.entries()); // força a leitura dos nomes para detectar codificação inválida
        } catch (IllegalArgumentException e) {
            zip = new ZipFile(path.toFile(), LEGACY_ZIP_CHARSET);
        } catch (ZipException e) {
            throw new ZipException("Não foi possível abrir " + displayName + ": arquivo ZIP inválido ou corrompido");
        }
        return new ZipImportSource(zip, displayName, maxEntryBytes);
    }

    private static boolean isRegularFile(ZipEntry entry) {
        String name = entry.getName();
        String baseName = name.substring(name.lastIndexOf('/') + 1);
        return !entry.isDirectory() && !name.startsWith("__MACOSX/") && !baseName.startsWith(".");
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
            return content;
        }
    }

    @Override
    public void close() throws IOException {
        zip.close();
    }
}
