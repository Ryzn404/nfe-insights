package com.nfeinsights.nfe;

/** Arquivo que não é uma NF-e 4.00 válida. A mensagem vai para o relatório de importação. */
public class InvalidNfeException extends RuntimeException {

    public InvalidNfeException(String message) {
        super(message);
    }

    public InvalidNfeException(String message, Throwable cause) {
        super(message, cause);
    }
}
