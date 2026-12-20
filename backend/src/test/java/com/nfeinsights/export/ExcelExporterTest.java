package com.nfeinsights.export;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.nfeinsights.invoice.InvoiceFilter;
import com.nfeinsights.invoice.InvoiceRepository;
import com.nfeinsights.support.IntegrationTest;
import com.nfeinsights.support.TestInvoices;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.time.Clock;
import java.time.LocalDate;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class ExcelExporterTest extends IntegrationTest {

    @Autowired
    private ExcelExporter exporter;

    @Autowired
    private InvoiceRepository invoices;

    @Autowired
    private Clock clock;

    private void seed() {
        TestInvoices.invoice()
                .number(1)
                .issuer("11222333000181", "Alfa Papéis", "SP")
                .date(LocalDate.of(2026, 1, 10))
                .taxes(18000, 2000, 5000, 1650, 7600, 20000)
                .item("Papel A4", "48025610", "5102", 60000)
                .item("Toner", "84439933", "5405", 40000)
                .save(invoices);
        TestInvoices.invoice()
                .number(2)
                .issuer("58290133000120", "Beta Canetas", "MG")
                .date(LocalDate.of(2026, 3, 5))
                .taxes(4500, 0, 0, 0, 0, 0)
                .item("Caneta", "96081000", "6102", 25000)
                .save(invoices);
    }

    private XSSFWorkbook export(InvoiceFilter filter) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        exporter.write(filter, out);
        return new XSSFWorkbook(new ByteArrayInputStream(out.toByteArray()));
    }

    @Test
    void workbookHasThreeSheetsWithHeaders() throws Exception {
        seed();

        try (XSSFWorkbook workbook = export(InvoiceFilter.NONE)) {
            assertThat(workbook.getNumberOfSheets()).isEqualTo(3);
            assertThat(workbook.getSheetName(0)).isEqualTo("Notas");
            assertThat(workbook.getSheetName(1)).isEqualTo("Itens");
            assertThat(workbook.getSheetName(2)).isEqualTo("Resumo");

            Row header = workbook.getSheet("Notas").getRow(0);
            assertThat(header.getCell(0).getStringCellValue()).isEqualTo("Chave de acesso");
            assertThat(workbook.getFontAt(header.getCell(0).getCellStyle().getFontIndex())
                            .getBold())
                    .isTrue();
            assertThat(workbook.getSheet("Itens").getRow(0).getCell(6).getStringCellValue())
                    .isEqualTo("Descrição");

            // Notas: mais recente primeiro; data e dinheiro como números formatados
            Row first = workbook.getSheet("Notas").getRow(1);
            assertThat(first.getCell(1).getNumericCellValue()).isEqualTo(2);
            assertThat(first.getCell(3).getCellType()).isEqualTo(CellType.NUMERIC);
            assertThat(first.getCell(3).getLocalDateTimeCellValue().toLocalDate())
                    .isEqualTo(LocalDate.of(2026, 3, 5));
            assertThat(first.getCell(3).getCellStyle().getDataFormatString()).isEqualTo("dd/mm/yyyy");
            assertThat(first.getCell(10).getNumericCellValue()).isEqualTo(250.00);
            assertThat(first.getCell(10).getCellStyle().getDataFormatString()).isEqualTo("R$ #,##0.00");
            assertThat(first.getCell(11).getNumericCellValue()).isEqualTo(45.00);

            Row item = workbook.getSheet("Itens").getRow(2);
            assertThat(item.getCell(6).getStringCellValue()).isEqualTo("Papel A4");
            assertThat(item.getCell(10).getCellType()).isEqualTo(CellType.NUMERIC);
            assertThat(item.getCell(10).getNumericCellValue()).isEqualTo(1.0);
            assertThat(item.getCell(11).getNumericCellValue()).isEqualTo(600.0);
            assertThat(item.getCell(12).getNumericCellValue()).isEqualTo(600.0);
            assertThat(item.getCell(12).getCellStyle().getDataFormatString()).isEqualTo("R$ #,##0.00");
        }
    }

    @Test
    void rowsRespectFilter() throws Exception {
        seed();

        try (XSSFWorkbook workbook = export(new InvoiceFilter(null, null, null, "MG", null))) {
            Sheet notes = workbook.getSheet("Notas");
            assertThat(notes.getLastRowNum()).isEqualTo(1);
            assertThat(notes.getRow(1).getCell(5).getStringCellValue()).isEqualTo("Beta Canetas");
            Sheet items = workbook.getSheet("Itens");
            assertThat(items.getLastRowNum()).isEqualTo(1);
            assertThat(items.getRow(1).getCell(6).getStringCellValue()).isEqualTo("Caneta");
        }

        try (XSSFWorkbook workbook = export(new InvoiceFilter(null, null, null, null, "toner"))) {
            assertThat(workbook.getSheet("Notas").getLastRowNum()).isEqualTo(1);
            assertThat(workbook.getSheet("Notas").getRow(1).getCell(1).getNumericCellValue())
                    .isEqualTo(1);
        }
    }

    @Test
    void summaryMatchesDashboardTotals() throws Exception {
        seed();

        try (XSSFWorkbook workbook = export(new InvoiceFilter(null, null, null, "SP", null))) {
            Sheet summary = workbook.getSheet("Resumo");
            // 100000 em notas SP; impostos 18000+2000+5000+1650+7600 = 34250 => 34,25%
            assertThat(value(summary, "Notas")).isEqualTo(1);
            assertThat(value(summary, "Fornecedores")).isEqualTo(1);
            assertThat(value(summary, "Total comprado")).isEqualTo(1000.00);
            assertThat(value(summary, "ICMS")).isEqualTo(180.00);
            assertThat(value(summary, "ICMS ST")).isEqualTo(20.00);
            assertThat(value(summary, "IPI")).isEqualTo(50.00);
            assertThat(value(summary, "PIS")).isEqualTo(16.50);
            assertThat(value(summary, "COFINS")).isEqualTo(76.00);
            assertThat(value(summary, "Tributos aproximados (vTotTrib)")).isEqualTo(200.00);
            assertThat(value(summary, "Carga tributária")).isEqualTo(34.25);
            assertThat(text(summary, "UF do fornecedor")).isEqualTo("SP");
            assertThat(text(summary, "Busca")).isEqualTo("Todos");
        }
    }

    @Test
    void endpointSendsXlsxAttachment() throws Exception {
        seed();

        byte[] body = mockMvc.perform(get("/api/export.xlsx").param("uf", "SP"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", ExportController.XLSX))
                .andExpect(header().string(
                                "Content-Disposition",
                                "attachment; filename=\"nfe-insights-" + LocalDate.now(clock) + ".xlsx\""))
                .andReturn()
                .getResponse()
                .getContentAsByteArray();

        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(body))) {
            assertThat(workbook.getSheet("Notas").getLastRowNum()).isEqualTo(1);
        }
    }

    private static Row find(Sheet sheet, String label) {
        for (Row row : sheet) {
            if (row.getCell(0) != null && label.equals(row.getCell(0).getStringCellValue())) {
                return row;
            }
        }
        throw new AssertionError("Linha não encontrada: " + label);
    }

    private static double value(Sheet sheet, String label) {
        return find(sheet, label).getCell(1).getNumericCellValue();
    }

    private static String text(Sheet sheet, String label) {
        return find(sheet, label).getCell(1).getStringCellValue();
    }
}
