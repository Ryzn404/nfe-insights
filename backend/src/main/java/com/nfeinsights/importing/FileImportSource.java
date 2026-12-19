package com.nfeinsights.importing;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Iterator;
import java.util.List;

/** Um XML enviado solto, já copiado para disco. */
public final class FileImportSource implements ImportSource {

    private final ImportFile file;

    public FileImportSource(Path path, String name, long maxFileBytes) {
        this.file = new ImportFile(name, () -> {
            if (Files.size(path) > maxFileBytes) {
                throw new InvalidFileException("Arquivo maior que " + Sizes.describe(maxFileBytes));
            }
            return Files.readAllBytes(path);
        });
    }

    @Override
    public int size() {
        return 1;
    }

    @Override
    public Iterator<ImportFile> iterator() {
        return List.of(file).iterator();
    }
}
