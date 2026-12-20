package com.nfeinsights.export;

import com.nfeinsights.invoice.InvoiceFilter;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Clock;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
class ExportController {

    static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    private final ExcelExporter exporter;
    private final Clock clock;

    ExportController(ExcelExporter exporter, Clock clock) {
        this.exporter = exporter;
        this.clock = clock;
    }

    @GetMapping("/api/export.xlsx")
    void export(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String issuer,
            @RequestParam(required = false) String uf,
            HttpServletResponse response)
            throws IOException {
        response.setContentType(XLSX);
        response.setHeader(
                "Content-Disposition", "attachment; filename=\"nfe-insights-" + LocalDate.now(clock) + ".xlsx\"");
        exporter.write(new InvoiceFilter(from, to, issuer, uf, q), response.getOutputStream());
    }
}
