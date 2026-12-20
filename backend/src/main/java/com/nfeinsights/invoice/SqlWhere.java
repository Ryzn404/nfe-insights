package com.nfeinsights.invoice;

import java.util.Map;

/** Cláusula {@code WHERE ...} (vazia quando não há filtro) e seus parâmetros nomeados. */
public record SqlWhere(String clause, Map<String, Object> params) {}
