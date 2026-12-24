package com.nfeinsights.invoice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doAnswer;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.nfeinsights.support.IntegrationTest;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** O que o app responde enquanto uma importação grava notas. */
class ConcurrentImportTest extends IntegrationTest {

    @MockitoSpyBean
    InvoiceQueries queries;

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
