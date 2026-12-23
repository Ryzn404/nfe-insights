package com.nfeinsights.dashboard;

import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.nfeinsights.importing.ImportJob;
import com.nfeinsights.importing.ImportJobRepository;
import com.nfeinsights.importing.ImportOrigin;
import com.nfeinsights.importing.ImportStatus;
import com.nfeinsights.invoice.InvoiceRepository;
import com.nfeinsights.support.IntegrationTest;
import com.nfeinsights.support.TestInvoices;
import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class DashboardControllerTest extends IntegrationTest {

    @Autowired
    private InvoiceRepository invoices;

    @Autowired
    private ImportJobRepository jobs;

    private void seed() {
        TestInvoices.invoice()
                .issuer("11222333000181", "Alfa Papéis", "SP")
                .date(LocalDate.of(2026, 1, 10))
                .taxes(18000, 2000, 5000, 1650, 7600, 20000)
                .item("Papel A4", "48025610", "5102", 100000)
                .save(invoices);
        TestInvoices.invoice()
                .issuer("58290133000120", "Beta Canetas", "MG")
                .date(LocalDate.of(2026, 3, 5))
                .item("Caneta", "96081000", "6102", 25000)
                .save(invoices);
    }

    @Test
    void dashboardEndpointReturnsJson() throws Exception {
        seed();

        mockMvc.perform(get("/api/dashboard"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.summary.invoiceCount").value(2))
                .andExpect(jsonPath("$.summary.supplierCount").value(2))
                .andExpect(jsonPath("$.summary.totalCents").value(125000))
                .andExpect(jsonPath("$.summary.taxes.icmsCents").value(18000))
                .andExpect(jsonPath("$.summary.taxes.approximateTaxesCents").value(20000))
                .andExpect(jsonPath("$.summary.taxCents").value(34250))
                .andExpect(jsonPath("$.summary.taxBurdenBasisPoints").value(2740))
                .andExpect(jsonPath("$.monthly.length()").value(3))
                .andExpect(jsonPath("$.monthly[0].month").value("2026-01"))
                .andExpect(jsonPath("$.topSuppliers[0].document").value("11222333000181"))
                .andExpect(jsonPath("$.topProducts[0].description").value("Papel A4"))
                .andExpect(jsonPath("$.topNcm[0].sampleDescription").value("Papel A4"))
                .andExpect(jsonPath("$.cfops[0].cfop").value("5102"));

        mockMvc.perform(get("/api/dashboard").param("uf", "MG").param("from", "2026-02-01"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.summary.invoiceCount").value(1))
                .andExpect(jsonPath("$.summary.totalCents").value(25000));
    }

    @Test
    void tellsWhichImportIsStillRunning() throws Exception {
        ImportJob job = jobs.save(ImportJob.queued(ImportOrigin.UPLOAD, 10, Instant.now()));

        mockMvc.perform(get("/api/dashboard"))
                .andExpect(jsonPath("$.runningImportId").value(job.getId().toString()));

        jobs.markFinished(job.getId(), ImportStatus.COMPLETED, Instant.now(), null);

        mockMvc.perform(get("/api/dashboard"))
                .andExpect(jsonPath("$.runningImportId").value(nullValue()));
    }

    @Test
    void invalidDateIs400() throws Exception {
        mockMvc.perform(get("/api/dashboard").param("from", "ontem")).andExpect(status().isBadRequest());
    }

    @Test
    void filtersEndpointListsSuppliersAndUfs() throws Exception {
        seed();

        mockMvc.perform(get("/api/filters"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.suppliers.length()").value(2))
                .andExpect(jsonPath("$.suppliers[0].name").value("Alfa Papéis"))
                .andExpect(jsonPath("$.suppliers[0].document").value("11222333000181"))
                .andExpect(jsonPath("$.suppliers[1].name").value("Beta Canetas"))
                .andExpect(jsonPath("$.ufs[0]").value("MG"))
                .andExpect(jsonPath("$.ufs[1]").value("SP"))
                .andExpect(jsonPath("$.minDate").value("2026-01-10"))
                .andExpect(jsonPath("$.maxDate").value("2026-03-05"));
    }
}
