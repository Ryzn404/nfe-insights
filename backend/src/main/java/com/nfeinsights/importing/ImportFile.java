package com.nfeinsights.importing;

import java.io.IOException;

/** Um arquivo a importar. O conteúdo é lido só quando chega a vez dele, para manter um XML por vez na memória. */
public record ImportFile(String name, ContentReader content) {

    @FunctionalInterface
    public interface ContentReader {
        /** Lança {@link InvalidFileException} quando o arquivo é recusado sem ser lido por inteiro. */
        byte[] read() throws IOException;
    }
}
