package com.nfeinsights.invoice;

import java.util.List;
import java.util.UUID;

/** {@code runningImportId} é a importação em andamento, se houver: até ela acabar, a lista está incompleta. */
public record InvoicePage(
        List<InvoiceSummary> content, int page, int size, long totalElements, int totalPages, UUID runningImportId) {}
