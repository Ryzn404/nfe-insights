package com.nfeinsights.importing;

import java.util.Iterator;
import java.util.List;

public final class InMemoryImportSource implements ImportSource {

    private final List<ImportFile> files;

    public InMemoryImportSource(List<ImportFile> files) {
        this.files = List.copyOf(files);
    }

    @Override
    public int size() {
        return files.size();
    }

    @Override
    public Iterator<ImportFile> iterator() {
        return files.iterator();
    }
}
