package com.nfeinsights.importing;

/** Arquivo recusado antes do parsing (por exemplo, maior que o limite por XML). */
public class InvalidFileException extends RuntimeException {

    public InvalidFileException(String message) {
        super(message);
    }
}
