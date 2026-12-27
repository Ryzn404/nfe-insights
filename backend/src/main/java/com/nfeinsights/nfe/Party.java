package com.nfeinsights.nfe;

/** Emitente ou destinatário. {@code document} é o CNPJ (14 posições) ou o CPF (11 dígitos). */
public record Party(String document, String name, String uf) {}
