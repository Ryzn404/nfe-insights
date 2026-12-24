package com.nfeinsights.invoice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.nfeinsights.dashboard.DashboardQueries;
import com.nfeinsights.support.IntegrationTest;
import com.nfeinsights.support.TestInvoices;
import java.io.ByteArrayInputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicReference;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** O que o app responde enquanto uma importação grava notas. */
class ConcurrentImportTest extends IntegrationTest {

    @MockitoSpyBean
    InvoiceQueries queries;

    @MockitoSpyBean
    DashboardQueries dashboard;

    @Autowired
    InvoiceRepository invoices;

    private final ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor();

    @AfterEach
    void closePool() {
        pool.close();
    }

    /** Com muitas notas, apagar leva segundos. As que entrassem nesse meio tempo sumiriam depois de o relatório as contar. */
    @Test
    void anImportOnlyStartsAfterTheDeletion() throws Exception {
        AtomicReference<Future<String>> sample = new AtomicReference<>();
        doAnswer(deletion -> {
                    sample.set(pool.submit(this::importSample));
                    try {
                        sample.get().get(1, TimeUnit.SECONDS);
                    } catch (TimeoutException waiting) {
                        // É o esperado: ela só começa quando este método terminar.
                    }
                    return deletion.callRealMethod();
                })
                .when(queries)
                .deleteEverything();

        mockMvc.perform(delete("/api/invoices")).andExpect(status().isNoContent());

        assertThat(sample.get().get(30, TimeUnit.SECONDS)).isEqualTo("COMPLETED");
        assertThat(invoices.count()).isEqualTo(300);
    }

    /** Cada número do painel vem de uma consulta: sem isto, o total não bate com a soma dos meses. */
    @Test
    void everyDashboardNumberIsFromTheSameMoment() throws Exception {
        saveInvoice("35260311222333000181550010000000011000000019");
        doAnswer(summary -> {
                    Object result = summary.callRealMethod();
                    saveInvoiceMeanwhile();
                    return result;
                })
                .when(dashboard)
                .summary(any());

        mockMvc.perform(get("/api/dashboard"))
                .andExpect(jsonPath("$.summary.invoiceCount").value(1))
                .andExpect(jsonPath("$.monthly[0].invoiceCount").value(1));
    }

    @Test
    void everySheetIsFromTheSameMoment() throws Exception {
        saveInvoice("35260311222333000181550010000000011000000019");
        doAnswer(summary -> {
                    saveInvoiceMeanwhile();
                    return summary.callRealMethod();
                })
                .when(dashboard)
                .summary(any());

        byte[] file = mockMvc.perform(get("/api/export.xlsx"))
                .andReturn()
                .getResponse()
                .getContentAsByteArray();

        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(file))) {
            double summaryCount = -1;
            for (var row : workbook.getSheet("Resumo")) {
                if (row.getCell(0).getStringCellValue().startsWith("Notas")) {
                    summaryCount = row.getCell(1).getNumericCellValue();
                }
            }
            assertThat(workbook.getSheet("Notas").getLastRowNum()).isEqualTo(1);
            assertThat(summaryCount).isEqualTo(1);
        }
    }

    private void saveInvoice(String accessKey) {
        TestInvoices.invoice()
                .accessKey(accessKey)
                .item("X", "11111111", "5102", 1000)
                .save(invoices);
    }

    private void saveInvoiceMeanwhile() throws Exception {
        pool.submit(() -> saveInvoice("35260311222333000181550010000000021000000024"))
                .get(10, TimeUnit.SECONDS);
    }

    private String importSample() throws Exception {
        String id = JsonPath.read(body(post("/api/imports/sample")), "$.id");
        while (true) {
            // Se a importação sumiu, a resposta é um 404, e "status" traz esse número.
            String status = String.valueOf(JsonPath.<Object>read(body(get("/api/imports/" + id)), "$.status"));
            if (!status.equals("QUEUED") && !status.equals("RUNNING")) {
                return status;
            }
            Thread.sleep(20);
        }
    }

    private String body(MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request).andReturn().getResponse().getContentAsString();
    }
}
