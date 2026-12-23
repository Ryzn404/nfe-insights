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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Importa um arquivo: faz o parsing fora da transação e, numa transação curta, grava a nota, a linha do relatório e
 * os contadores do job. Assim cada arquivo é atômico e um arquivo ruim nunca derruba os outros.
 */
@Component
class FileImporter {

    static final int MAX_MESSAGE_LENGTH = 1000;

    private static final Logger log = LoggerFactory.getLogger(FileImporter.class);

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
        String fileName = printable(file.name());
        Evaluation evaluation = evaluate(fileName, file);
        try {
            return save(jobId, index, fileName, evaluation);
        } catch (RuntimeException e) {
            return save(jobId, index, fileName, afterFailedSave(fileName, evaluation, e));
        }
    }

    private FileOutcome save(UUID jobId, int index, String fileName, Evaluation evaluation) {
        return transaction.execute(status -> record(jobId, index, fileName, evaluation));
    }

    /**
     * Se outra importação gravou a mesma chave entre a checagem e o insert, a segunda tentativa encontra a nota e
     * registra a duplicata. Qualquer outra falha vira um arquivo inválido, e o lote continua.
     */
    private Evaluation afterFailedSave(String fileName, Evaluation evaluation, RuntimeException failure) {
        if (evaluation.invoice() == null
                || invoices.existsByAccessKey(evaluation.invoice().accessKey())) {
            return evaluation;
        }
        log.warn("Não foi possível gravar {}", fileName, failure);
        return Evaluation.invalid("Não foi possível gravar a nota no banco de dados.");
    }

    private Evaluation evaluate(String fileName, ImportFile file) {
        if (!fileName.toLowerCase(Locale.ROOT).endsWith(".xml")) {
            return Evaluation.invalid("Arquivo ignorado: não é .xml");
        }
        try {
            return Evaluation.parsed(
                    parser.parse(new ByteArrayInputStream(file.content().read())));
        } catch (InvalidNfeException | InvalidFileException e) {
            return Evaluation.invalid(e.getMessage());
        } catch (IOException e) {
            log.warn("Não foi possível ler {}", fileName, e);
            return Evaluation.invalid("Não foi possível ler o arquivo.");
        } catch (RuntimeException | StackOverflowError e) {
            // Um conteúdo que o parser não previu não pode parar os outros arquivos do lote.
            log.warn("Erro inesperado ao ler {}", fileName, e);
            return Evaluation.invalid("Erro inesperado ao ler o arquivo.");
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

    /** Nomes dentro de um ZIP podem trazer caracteres de controle, e o PostgreSQL recusa o NUL. */
    private static String printable(String fileName) {
        return fileName.replaceAll("\\p{Cc}", "");
    }

    static String truncate(String text, int max) {
        if (text == null || text.length() <= max) {
            return text;
        }
        // Um emoji ocupa dois chars: cortado ao meio, ele quebraria o JSON do relatório.
        int end = Character.isHighSurrogate(text.charAt(max - 2)) ? max - 2 : max - 1;
        return text.substring(0, end) + "…";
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
