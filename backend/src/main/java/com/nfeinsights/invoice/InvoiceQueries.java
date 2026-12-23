package com.nfeinsights.invoice;

import com.nfeinsights.importing.ImportJobRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** Listagem filtrada de notas (SQL explícito) e limpeza total da base de demonstração. */
@Repository
class InvoiceQueries {

    static final int MAX_PAGE_SIZE = 100;

    private final JdbcClient jdbc;
    private final ImportJobRepository imports;

    InvoiceQueries(JdbcClient jdbc, ImportJobRepository imports) {
        this.jdbc = jdbc;
        this.imports = imports;
    }

    InvoicePage list(InvoiceFilter filter, int page, int size) {
        // Antes das notas: se já não há importação rodando, a lista está completa.
        UUID runningImport = imports.running().orElse(null);
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        SqlWhere where = filter.where("i");
        long total = jdbc.sql("SELECT COUNT(*) FROM invoice i " + where.clause())
                .params(where.params())
                .query(Long.class)
                .single();
        List<InvoiceSummary> content = jdbc.sql("SELECT i.id, i.access_key, i.invoice_number, i.series, i.issue_date,"
                        + " i.issuer_document, i.issuer_name, i.issuer_uf, i.total_cents,"
                        + " (SELECT COUNT(*) FROM invoice_item c WHERE c.invoice_id = i.id) AS item_count"
                        + " FROM invoice i " + where.clause()
                        + " ORDER BY i.issue_date DESC, i.issued_at DESC, i.id DESC LIMIT :limit OFFSET :offset")
                .params(where.params())
                .param("limit", safeSize)
                .param("offset", (long) safePage * safeSize)
                .query((rs, n) -> new InvoiceSummary(
                        rs.getLong("id"),
                        rs.getString("access_key"),
                        rs.getInt("invoice_number"),
                        rs.getInt("series"),
                        rs.getObject("issue_date", LocalDate.class),
                        rs.getString("issuer_document"),
                        rs.getString("issuer_name"),
                        rs.getString("issuer_uf"),
                        rs.getLong("item_count"),
                        rs.getLong("total_cents")))
                .list();
        int totalPages = (int) ((total + safeSize - 1) / safeSize);
        return new InvoicePage(content, safePage, safeSize, total, totalPages, runningImport);
    }

    /** Apaga notas, itens, jobs e resultados de importação, para a demonstração recomeçar do zero. */
    @Transactional
    void deleteEverything() {
        for (String table : new String[] {"import_file_result", "import_job", "invoice_item", "invoice"}) {
            jdbc.sql("DELETE FROM " + table).update();
        }
    }
}
