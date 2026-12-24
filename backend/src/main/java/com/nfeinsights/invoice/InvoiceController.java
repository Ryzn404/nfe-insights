package com.nfeinsights.invoice;

import com.nfeinsights.importing.ImportJobRepository;
import com.nfeinsights.importing.ImportService;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/invoices")
class InvoiceController {

    private final InvoiceQueries queries;
    private final InvoiceRepository invoices;
    private final ImportJobRepository imports;
    private final ImportService importService;

    InvoiceController(
            InvoiceQueries queries,
            InvoiceRepository invoices,
            ImportJobRepository imports,
            ImportService importService) {
        this.queries = queries;
        this.invoices = invoices;
        this.imports = imports;
        this.importService = importService;
    }

    @GetMapping
    InvoicePage list(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String issuer,
            @RequestParam(required = false) String uf,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return queries.list(new InvoiceFilter(from, to, issuer, uf, q), page, size);
    }

    @GetMapping("/{id}")
    InvoiceDetail get(@PathVariable long id) {
        return invoices.findWithItemsById(id)
                .map(InvoiceDetail::from)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Nota não encontrada."));
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deleteAll() {
        // Apagar tudo no meio de uma importação a deixaria sem registro.
        if (!importService.deleteWhileIdle(queries::deleteEverything)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Há uma importação em andamento. Aguarde ela terminar para apagar os dados.");
        }
    }
}
