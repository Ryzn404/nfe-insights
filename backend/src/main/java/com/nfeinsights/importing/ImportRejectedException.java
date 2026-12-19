package com.nfeinsights.importing;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Envio recusado antes de criar o job (sem arquivos, acima do limite, ZIP corrompido). Vira Problem Details. */
public class ImportRejectedException extends ResponseStatusException {

    public ImportRejectedException(String reason) {
        super(HttpStatus.BAD_REQUEST, reason);
    }
}
