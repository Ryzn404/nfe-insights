package com.nfeinsights.importing;

import java.io.Closeable;
import java.io.IOException;

/** Conjunto de arquivos de uma importação: um ZIP, XMLs soltos ou os dados de exemplo gerados em memória. */
public interface ImportSource extends Iterable<ImportFile>, Closeable {

    /** Quantidade de arquivos, conhecida antes do processamento para o progresso e o limite por importação. */
    int size();

    @Override
    default void close() throws IOException {}
}
