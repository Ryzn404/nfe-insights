package com.nfeinsights.export;

import com.nfeinsights.dashboard.DashboardQueries;
import com.nfeinsights.dashboard.DashboardResponse.Summary;
import com.nfeinsights.invoice.InvoiceFilter;
import com.nfeinsights.invoice.SqlWhere;
import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.DataFormat;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/** Gera a planilha Notas / Itens / Resumo com o mesmo filtro da lista. Dinheiro em centavos vira número só na célula. */
@Component
public class ExcelExporter {

    static final String MONEY_FORMAT = "R$ #,##0.00";
    static final String DATE_FORMAT = "dd/mm/yyyy";
    private static final DateTimeFormatter BR_DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private static final String[] TAX_COLUMNS = {
        "ICMS", "ICMS ST", "IPI", "PIS", "COFINS", "Tributos aproximados (vTotTrib)"
    };
    private static final String[] TAX_SQL = {
        "%s.icms_cents",
        "%s.icms_st_cents",
        "%s.ipi_cents",
        "%s.pis_cents",
        "%s.cofins_cents",
        "%s.approximate_taxes_cents"
    };

    private final JdbcClient jdbc;
    private final DashboardQueries dashboard;
    private final TransactionTemplate sameMoment;

    ExcelExporter(JdbcClient jdbc, DashboardQueries dashboard, PlatformTransactionManager transactions) {
        this.jdbc = jdbc;
        this.dashboard = dashboard;
        this.sameMoment = new TransactionTemplate(transactions);
        sameMoment.setReadOnly(true);
        sameMoment.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ);
    }

    public void write(InvoiceFilter filter, OutputStream out) throws IOException {
        SXSSFWorkbook workbook = new SXSSFWorkbook(100);
        try {
            Styles styles = new Styles(workbook);
            // As três abas veem o mesmo momento do banco: durante uma importação, o Resumo bate com a aba Notas.
            sameMoment.executeWithoutResult(transaction -> {
                writeInvoices(workbook, styles, filter);
                writeItems(workbook, styles, filter);
                writeSummary(workbook, styles, filter);
            });
            // Fora da transação: quem baixa devagar não segura uma conexão do banco.
            workbook.write(out);
        } finally {
            workbook.close();
            workbook.dispose();
        }
    }

    private void writeInvoices(SXSSFWorkbook workbook, Styles styles, InvoiceFilter filter) {
        Sheet sheet = workbook.createSheet("Notas");
        header(
                sheet,
                styles,
                concat(
                        new String[] {
                            "Chave de acesso",
                            "Número",
                            "Série",
                            "Emissão",
                            "CNPJ emitente",
                            "Emitente",
                            "UF emitente",
                            "Documento destinatário",
                            "Destinatário",
                            "UF destinatário",
                            "Total"
                        },
                        TAX_COLUMNS));
        SqlWhere where = filter.where("i");
        int[] rowNumber = {1};
        jdbc.sql("SELECT i.access_key, i.invoice_number, i.series, i.issue_date, i.issuer_document, i.issuer_name,"
                        + " i.issuer_uf, i.recipient_document, i.recipient_name, i.recipient_uf, i.total_cents, "
                        + taxSelect("i") + " FROM invoice i " + where.clause()
                        + " ORDER BY i.issue_date DESC, i.issued_at DESC, i.id DESC")
                .params(where.params())
                .query((org.springframework.jdbc.core.RowCallbackHandler) rs -> {
                    Row row = sheet.createRow(rowNumber[0]++);
                    int c = 0;
                    text(row, c++, rs.getString("access_key"));
                    number(row, c++, rs.getInt("invoice_number"), null);
                    number(row, c++, rs.getInt("series"), null);
                    date(row, c++, rs.getObject("issue_date", LocalDate.class), styles);
                    text(row, c++, rs.getString("issuer_document"));
                    text(row, c++, rs.getString("issuer_name"));
                    text(row, c++, rs.getString("issuer_uf"));
                    text(row, c++, rs.getString("recipient_document"));
                    text(row, c++, rs.getString("recipient_name"));
                    text(row, c++, rs.getString("recipient_uf"));
                    money(row, c++, rs.getLong("total_cents"), styles);
                    taxes(row, c, rs, styles);
                });
        widths(sheet, 15);
    }

    private void writeItems(SXSSFWorkbook workbook, Styles styles, InvoiceFilter filter) {
        Sheet sheet = workbook.createSheet("Itens");
        header(
                sheet,
                styles,
                concat(
                        new String[] {
                            "Chave de acesso",
                            "Número da nota",
                            "Emissão",
                            "Emitente",
                            "Item",
                            "Código",
                            "Descrição",
                            "NCM",
                            "CFOP",
                            "Unidade",
                            "Quantidade",
                            "Valor unitário",
                            "Total"
                        },
                        TAX_COLUMNS));
        SqlWhere where = filter.where("i");
        int[] rowNumber = {1};
        jdbc.sql("SELECT i.access_key, i.invoice_number, i.issue_date, i.issuer_name, it.item_number,"
                        + " it.product_code, it.description, it.ncm, it.cfop, it.unit, it.quantity, it.unit_price,"
                        + " it.total_cents, " + taxSelect("it")
                        + " FROM invoice_item it JOIN invoice i ON i.id = it.invoice_id " + where.clause()
                        + " ORDER BY i.issue_date DESC, i.issued_at DESC, i.id DESC, it.item_number")
                .params(where.params())
                .query((org.springframework.jdbc.core.RowCallbackHandler) rs -> {
                    Row row = sheet.createRow(rowNumber[0]++);
                    int c = 0;
                    text(row, c++, rs.getString("access_key"));
                    number(row, c++, rs.getInt("invoice_number"), null);
                    date(row, c++, rs.getObject("issue_date", LocalDate.class), styles);
                    text(row, c++, rs.getString("issuer_name"));
                    number(row, c++, rs.getInt("item_number"), null);
                    text(row, c++, rs.getString("product_code"));
                    text(row, c++, rs.getString("description"));
                    text(row, c++, rs.getString("ncm"));
                    text(row, c++, rs.getString("cfop"));
                    text(row, c++, rs.getString("unit"));
                    number(row, c++, rs.getBigDecimal("quantity").doubleValue(), styles.quantity);
                    number(row, c++, rs.getBigDecimal("unit_price").doubleValue(), styles.unitPrice);
                    money(row, c++, rs.getLong("total_cents"), styles);
                    taxes(row, c, rs, styles);
                });
        widths(sheet, 13);
    }

    private void writeSummary(SXSSFWorkbook workbook, Styles styles, InvoiceFilter filter) {
        Sheet sheet = workbook.createSheet("Resumo");
        Summary summary = dashboard.summary(filter);
        int r = 0;
        header(sheet, styles, new String[] {"Indicador", "Valor"});
        r = 1;
        r = summaryRow(sheet, r, "Notas", summary.invoiceCount(), null);
        r = summaryRow(sheet, r, "Fornecedores", summary.supplierCount(), null);
        r = moneyRow(sheet, r, "Total comprado", summary.totalCents(), styles);
        r = moneyRow(sheet, r, "ICMS", summary.taxes().icmsCents(), styles);
        r = moneyRow(sheet, r, "ICMS ST", summary.taxes().icmsStCents(), styles);
        r = moneyRow(sheet, r, "IPI", summary.taxes().ipiCents(), styles);
        r = moneyRow(sheet, r, "PIS", summary.taxes().pisCents(), styles);
        r = moneyRow(sheet, r, "COFINS", summary.taxes().cofinsCents(), styles);
        r = moneyRow(
                sheet, r, "Tributos aproximados (vTotTrib)", summary.taxes().approximateTaxesCents(), styles);
        r = moneyRow(sheet, r, "Total de impostos (ICMS+ST+IPI+PIS+COFINS)", summary.taxCents(), styles);
        Row burden = sheet.createRow(r++);
        text(burden, 0, "Carga tributária");
        number(burden, 1, BigDecimal.valueOf(summary.taxBurdenBasisPoints(), 2).doubleValue(), styles.percent);
        r++;
        Row title = sheet.createRow(r++);
        text(title, 0, "Filtros aplicados");
        title.getCell(0).setCellStyle(styles.header);
        r = textRow(
                sheet,
                r,
                "Período inicial",
                filter.from() == null ? "Todos" : filter.from().format(BR_DATE));
        r = textRow(
                sheet,
                r,
                "Período final",
                filter.to() == null ? "Todos" : filter.to().format(BR_DATE));
        r = textRow(sheet, r, "Fornecedor (CNPJ)", blankToAll(filter.issuerDocument()));
        r = textRow(sheet, r, "UF do fornecedor", blankToAll(filter.uf()));
        textRow(sheet, r, "Busca", blankToAll(filter.query()));
        sheet.setColumnWidth(0, 45 * 256);
        sheet.setColumnWidth(1, 22 * 256);
    }

    private static String blankToAll(String value) {
        return value == null || value.isBlank() ? "Todos" : value.trim();
    }

    private static int summaryRow(Sheet sheet, int r, String label, long value, CellStyle style) {
        Row row = sheet.createRow(r);
        text(row, 0, label);
        number(row, 1, value, style);
        return r + 1;
    }

    private static int moneyRow(Sheet sheet, int r, String label, long cents, Styles styles) {
        Row row = sheet.createRow(r);
        text(row, 0, label);
        money(row, 1, cents, styles);
        return r + 1;
    }

    private static int textRow(Sheet sheet, int r, String label, String value) {
        Row row = sheet.createRow(r);
        text(row, 0, label);
        text(row, 1, value);
        return r + 1;
    }

    private static String taxSelect(String alias) {
        String[] columns = new String[TAX_SQL.length];
        for (int k = 0; k < TAX_SQL.length; k++) {
            columns[k] = TAX_SQL[k].formatted(alias) + " AS tax_" + k;
        }
        return String.join(", ", columns);
    }

    private static void taxes(Row row, int firstColumn, ResultSet rs, Styles styles) throws SQLException {
        for (int k = 0; k < TAX_SQL.length; k++) {
            money(row, firstColumn + k, rs.getLong("tax_" + k), styles);
        }
    }

    private static void header(Sheet sheet, Styles styles, String[] titles) {
        Row row = sheet.createRow(0);
        for (int c = 0; c < titles.length; c++) {
            row.createCell(c).setCellValue(titles[c]);
            row.getCell(c).setCellStyle(styles.header);
        }
    }

    private static void widths(Sheet sheet, int columns) {
        for (int c = 0; c < columns; c++) {
            sheet.setColumnWidth(c, 18 * 256);
        }
    }

    private static String[] concat(String[] a, String[] b) {
        String[] all = new String[a.length + b.length];
        System.arraycopy(a, 0, all, 0, a.length);
        System.arraycopy(b, 0, all, a.length, b.length);
        return all;
    }

    private static void text(Row row, int column, String value) {
        if (value != null) {
            row.createCell(column).setCellValue(value);
        }
    }

    private static void number(Row row, int column, double value, CellStyle style) {
        var cell = row.createCell(column);
        cell.setCellValue(value);
        if (style != null) {
            cell.setCellStyle(style);
        }
    }

    /** O double só existe aqui, na célula: o cálculo todo é em centavos inteiros. */
    private static void money(Row row, int column, long cents, Styles styles) {
        number(row, column, BigDecimal.valueOf(cents, 2).doubleValue(), styles.money);
    }

    private static void date(Row row, int column, LocalDate value, Styles styles) {
        if (value != null) {
            var cell = row.createCell(column);
            cell.setCellValue(value);
            cell.setCellStyle(styles.date);
        }
    }

    private static final class Styles {
        final CellStyle header;
        final CellStyle money;
        final CellStyle date;
        final CellStyle quantity;
        final CellStyle unitPrice;
        final CellStyle percent;

        Styles(SXSSFWorkbook workbook) {
            DataFormat format = workbook.createDataFormat();
            Font bold = workbook.createFont();
            bold.setBold(true);
            header = workbook.createCellStyle();
            header.setFont(bold);
            money = styleWith(workbook, format.getFormat(MONEY_FORMAT));
            date = styleWith(workbook, format.getFormat(DATE_FORMAT));
            quantity = styleWith(workbook, format.getFormat("#,##0.0000"));
            unitPrice = styleWith(workbook, format.getFormat("#,##0.0000000000"));
            percent = styleWith(workbook, format.getFormat("0.00\"%\""));
        }

        private static CellStyle styleWith(SXSSFWorkbook workbook, short format) {
            CellStyle style = workbook.createCellStyle();
            style.setDataFormat(format);
            return style;
        }
    }
}
