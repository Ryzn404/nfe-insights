package com.nfeinsights.importing;

import com.nfeinsights.invoice.Invoice;
import com.nfeinsights.invoice.InvoiceRepository;
import com.nfeinsights.nfe.InvalidNfeException;
import com.nfeinsights.nfe.NfeParser;
import com.nfeinsights.nfe.ParsedInvoice;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.time.Clock;
import java.util.Locale;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Importa um arquivo: faz o parsing fora da transação e, numa transação curta, grava a nota, a linha do relatório e
 * os contadores do job. Assim cada arquivo é atômico e um arquivo ruim nunca derruba os outros.
 */
@Component
class FileImporter {

    private static final int MAX_MESSAGE_LENGTH = 1000;

    private final NfeParser parser;
    private final InvoiceRepository invoices;
    private final ImportFileResultRepository results;
    private final ImportJobRepository jobs;
    private final TransactionTemplate transaction;
    private final Clock clock;

    FileImporter(
            NfeParser parser,
            InvoiceRepository invoices,
            ImportFileResultRepository results,
            ImportJobRepository jobs,
            TransactionTemplate transaction,
            Clock clock) {
        this.parser = parser;
        this.invoices = invoices;
        this.results = results;
        this.jobs = jobs;
        this.transaction = transaction;
        this.clock = clock;
    }

    FileOutcome importFile(UUID jobId, int index, ImportFile file) {
        Evaluation evaluation = evaluate(file);
        try {
            return transaction.execute(status -> record(jobId, index, file.name(), evaluation));
        } catch (DataIntegrityViolationException e) {
            // Outra importação gravou a mesma chave entre a checagem e o insert.
            String key = evaluation.invoice().accessKey();
            Evaluation retry = invoices.existsByAccessKey(key)
                    ? evaluation
                    : Evaluation.invalid("Não foi possível gravar a nota: "
                            + e.getMostSpecificCause().getMessage());
            return transaction.execute(status -> record(jobId, index, file.name(), retry));
        }
    }

    private Evaluation evaluate(ImportFile file) {
        if (!file.name().toLowerCase(Locale.ROOT).endsWith(".xml")) {
            return Evaluation.invalid("Arquivo ignorado: não é .xml");
        }
        try {
            return Evaluation.parsed(
                    parser.parse(new ByteArrayInputStream(file.content().read())));
        } catch (InvalidNfeException | InvalidFileException e) {
            return Evaluation.invalid(e.getMessage());
        } catch (IOException e) {
            return Evaluation.invalid("Não foi possível ler o arquivo: " + e.getMessage());
        }
    }

    private FileOutcome record(UUID jobId, int index, String fileName, Evaluation evaluation) {
        ParsedInvoice parsed = evaluation.invoice();
        FileOutcome outcome;
        String message = evaluation.error();
        Long invoiceId = null;
        if (parsed == null) {
            outcome = FileOutcome.INVALID;
        } else if (invoices.existsByAccessKey(parsed.accessKey())) {
            outcome = FileOutcome.DUPLICATE;
            message = "Nota já importada anteriormente (mesma chave de acesso)";
        } else {
            invoiceId =
                    invoices.saveAndFlush(Invoice.from(parsed, clock.instant())).getId();
            outcome = FileOutcome.IMPORTED;
        }
        results.save(new ImportFileResult(
                jobId,
                index,
                truncate(fileName, 500),
                outcome,
                truncate(message, MAX_MESSAGE_LENGTH),
                parsed == null ? null : parsed.accessKey(),
                invoiceId));
        jobs.countProcessedFile(
                jobId,
                outcome == FileOutcome.IMPORTED ? 1 : 0,
                outcome == FileOutcome.DUPLICATE ? 1 : 0,
                outcome == FileOutcome.INVALID ? 1 : 0);
        return outcome;
    }

    private static String truncate(String text, int max) {
        return text == null || text.length() <= max ? text : text.substring(0, max - 1) + "…";
    }

    private record Evaluation(ParsedInvoice invoice, String error) {

        static Evaluation parsed(ParsedInvoice invoice) {
            return new Evaluation(invoice, null);
        }

        static Evaluation invalid(String error) {
            return new Evaluation(null, error);
        }
    }
}
