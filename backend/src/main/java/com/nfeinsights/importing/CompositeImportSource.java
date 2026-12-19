package com.nfeinsights.importing;

import java.io.IOException;
import java.util.Iterator;
import java.util.List;

/** Vários arquivos enviados juntos (ZIPs e XMLs), processados na ordem em que chegaram. */
public final class CompositeImportSource implements ImportSource {

    private final List<ImportSource> sources;

    public CompositeImportSource(List<ImportSource> sources) {
        this.sources = List.copyOf(sources);
    }

    @Override
    public int size() {
        return sources.stream().mapToInt(ImportSource::size).sum();
    }

    @Override
    public Iterator<ImportFile> iterator() {
        return sources.stream()
                .flatMap(source -> java.util.stream.StreamSupport.stream(source.spliterator(), false))
                .iterator();
    }

    @Override
    public void close() throws IOException {
        IOException failure = null;
        for (ImportSource source : sources) {
            try {
                source.close();
            } catch (IOException e) {
                failure = e;
            }
        }
        if (failure != null) {
            throw failure;
        }
    }
}
