package com.nfeinsights.invoice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.nfeinsights.nfe.NfeParser;
import com.nfeinsights.support.IntegrationTest;
import com.nfeinsights.support.TestInvoices;
import java.io.ByteArrayInputStream;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class InvoiceControllerTest extends IntegrationTest {

    @Autowired
    private InvoiceRepository invoices;

    @Autowired
    private NfeParser parser;

    @Test
    void listsPagedNewestFirst() throws Exception {
        for (int day = 1; day <= 5; day++) {
            TestInvoices.invoice()
                    .number(day)
                    .date(LocalDate.of(2026, 2, day))
                    .item("Item " + day, "11111111", "5102", 1000L * day)
                    .save(invoices);
        }

        mockMvc.perform(get("/api/invoices").param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.content[0].number").value(5))
                .andExpect(jsonPath("$.content[0].issueDate").value("2026-02-05"))
                .andExpect(jsonPath("$.content[0].itemCount").value(1))
                .andExpect(jsonPath("$.content[0].totalCents").value(5000))
                .andExpect(jsonPath("$.content[1].number").value(4))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.totalElements").value(5))
                .andExpect(jsonPath("$.totalPages").value(3));

        mockMvc.perform(get("/api/invoices").param("size", "2").param("page", "2"))
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].number").value(1));

        mockMvc.perform(get("/api/invoices").param("size", "5000"))
                .andExpect(jsonPath("$.size").value(100));
    }

    @Test
    void searchMatchesItemDescription() throws Exception {
        TestInvoices.invoice()
                .number(1)
                .item("Papel Sulfite A4", "48025610", "5102", 1000)
                .save(invoices);
        TestInvoices.invoice()
                .number(2)
                .item("Caneta azul", "96081000", "5102", 2000)
                .save(invoices);

        mockMvc.perform(get("/api/invoices").param("q", "sulfite"))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].number").value(1));
        // % do usuário é literal, não curinga
        mockMvc.perform(get("/api/invoices").param("q", "%"))
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void searchMatchesAccessKeyFragment() throws Exception {
        TestInvoices.invoice()
                .number(10)
                .accessKey("35260311222333000181550010000000101234567890")
                .item("X", "11111111", "5102", 1000)
                .save(invoices);
        TestInvoices.invoice().number(11).item("Y", "11111111", "5102", 1000).save(invoices);

        mockMvc.perform(get("/api/invoices").param("q", "0181550010000000101"))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].number").value(10));
        // número exato
        mockMvc.perform(get("/api/invoices").param("q", "11"))
                .andExpect(jsonPath("$.content[0].number").value(11));
    }

    @Test
    void detailIncludesItemsWithDecimalStrings() throws Exception {
        var parsed = parser.parse(new ByteArrayInputStream(fixtureBytes("nfeproc-lucro-real.xml")));
        Invoice saved = invoices.save(Invoice.from(parsed, Instant.parse("2026-12-19T12:00:00Z")));

        mockMvc.perform(get("/api/invoices/" + saved.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(saved.getId()))
                .andExpect(jsonPath("$.accessKey").value(parsed.accessKey()))
                .andExpect(jsonPath("$.issueDate").value("2026-03-15"))
                .andExpect(jsonPath("$.issuerName").value("Distribuidora Exemplo de Papéis Ltda"))
                .andExpect(jsonPath("$.recipientDocument").value("58290133000120"))
                .andExpect(jsonPath("$.totalCents").value(286681))
                .andExpect(jsonPath("$.taxes.icmsCents").value(parsed.taxes().icmsCents()))
                .andExpect(jsonPath("$.items.length()").value(3))
                .andExpect(jsonPath("$.items[0].itemNumber").value(1))
                .andExpect(jsonPath("$.items[0].ncm").value("48025610"))
                .andExpect(jsonPath("$.items[0].quantity").isString())
                .andExpect(jsonPath("$.items[2].unitPrice").value("45.3333333333"))
                .andExpect(jsonPath("$.items[2].taxes.icmsCents")
                        .value(parsed.items().get(2).taxes().icmsCents()));
    }

    @Test
    void unknownInvoiceIs404() throws Exception {
        mockMvc.perform(get("/api/invoices/999999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Nota não encontrada."));
    }

    @Test
    void listTellsWhichImportIsStillRunning() throws Exception {
        UUID job = UUID.randomUUID();
        jdbc.sql("INSERT INTO import_job (id, origin, status, total_files, processed_files, imported_count,"
                        + " duplicate_count, invalid_count, created_at) VALUES (:id, 'UPLOAD', 'QUEUED',"
                        + " 10, 0, 0, 0, 0, :createdAt)")
                .param("id", job)
                .param("createdAt", OffsetDateTime.now())
                .update();

        mockMvc.perform(get("/api/invoices"))
                .andExpect(jsonPath("$.runningImportId").value(job.toString()));

        jdbc.sql("UPDATE import_job SET status = 'FAILED'").update();

        mockMvc.perform(get("/api/invoices"))
                .andExpect(jsonPath("$.runningImportId").value(nullValue()));
    }

    @Test
    void deleteAllIsRefusedWhileAnImportIsRunning() throws Exception {
        TestInvoices.invoice().item("X", "11111111", "5102", 1000).save(invoices);
        jdbc.sql("INSERT INTO import_job (id, origin, status, total_files, processed_files, imported_count,"
                        + " duplicate_count, invalid_count, created_at) VALUES (:id, 'UPLOAD', 'RUNNING',"
                        + " 10, 3, 3, 0, 0, :createdAt)")
                .param("id", UUID.randomUUID())
                .param("createdAt", OffsetDateTime.now())
                .update();

        mockMvc.perform(delete("/api/invoices"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail")
                        .value("Há uma importação em andamento. Aguarde ela terminar para apagar os dados."));

        assertThat(jdbc.sql("SELECT COUNT(*) FROM invoice").query(Long.class).single())
                .isEqualTo(1);
    }

    @Test
    void deleteAllEmptiesDatabase() throws Exception {
        TestInvoices.invoice().item("X", "11111111", "5102", 1000).save(invoices);
        jdbc.sql("INSERT INTO import_job (id, origin, status, total_files, processed_files, imported_count,"
                        + " duplicate_count, invalid_count, created_at) VALUES (:id, 'UPLOAD', 'COMPLETED',"
                        + " 0, 0, 0, 0, 0, :createdAt)")
                .param("id", UUID.randomUUID())
                .param("createdAt", OffsetDateTime.now())
                .update();

        mockMvc.perform(delete("/api/invoices")).andExpect(status().isNoContent());

        for (String table : new String[] {"invoice", "invoice_item", "import_job", "import_file_result"}) {
            assertThat(jdbc.sql("SELECT COUNT(*) FROM " + table)
                            .query(Long.class)
                            .single())
                    .as(table)
                    .isZero();
        }
    }

    @Test
    void searchMatchesCnpjAndKeyAsShownOnScreen() throws Exception {
        String key = "35260311222333000181550010000000011000000019";
        TestInvoices.invoice()
                .accessKey(key)
                .issuer("11222333000181", "Fornecedor Pontuado", "SP")
                .item("A", "11111111", "5102", 1000)
                .save(invoices);
        TestInvoices.invoice()
                .issuer("99888777000166", "Outro", "SP")
                .item("B", "11111111", "5102", 1000)
                .save(invoices);

        for (String query :
                new String[] {"11.222.333/0001-81", "3526 0311 2223 3300 0181 5500 1000 0000 0110 0000 0019"}) {
            mockMvc.perform(get("/api/invoices").param("q", query))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.totalElements").value(1))
                    .andExpect(jsonPath("$.content[0].accessKey").value(key));
        }
    }

    @Test
    void searchMatchesCnpjWithLettersHoweverItIsTyped() throws Exception {
        String key = "35261212ABC34501DE35550010000001231123456781";
        TestInvoices.invoice()
                .accessKey(key)
                .issuer("12ABC34501DE35", "Empresa Nova", "SP")
                .item("A", "11111111", "5102", 1000)
                .save(invoices);
        TestInvoices.invoice()
                .issuer("99888777000166", "Outro", "SP")
                .item("B", "11111111", "5102", 1000)
                .save(invoices);

        for (String query : new String[] {
            "12.ABC.345/01DE-35",
            "12ABC34501DE35",
            "12abc34501de35",
            "12.abc.345",
            "abc345",
            key,
            "3526 1212 ABC3 4501 DE35 5500 1000 0001 2311 2345 6781"
        }) {
            mockMvc.perform(get("/api/invoices").param("q", query))
                    .andExpect(jsonPath("$.totalElements").value(1))
                    .andExpect(jsonPath("$.content[0].issuerDocument").value("12ABC34501DE35"));
        }
    }

    /** As letras do CNPJ são sorteadas: um que contenha LUZ ou DE não tem nada a ver com a busca por essas palavras. */
    @Test
    void commonWordsDoNotMatchTheLettersOfACnpj() throws Exception {
        TestInvoices.invoice()
                .issuer("LUZSADE00A1B55", "Empresa Nova", "SP")
                .item("Papel", "48025610", "5102", 1000)
                .save(invoices);
        TestInvoices.invoice()
                .issuer("99888777000166", "Outro", "SP")
                .item("Luz de mesa S/A", "94052000", "5102", 1000)
                .save(invoices);

        for (String query : new String[] {"luz", "LUZ", "de", "s/a"}) {
            mockMvc.perform(get("/api/invoices").param("q", query))
                    .andExpect(jsonPath("$.totalElements").value(1))
                    .andExpect(jsonPath("$.content[0].issuerName").value("Outro"));
        }
    }

    @Test
    void searchIgnoresAccentsAndExtraSpaces() throws Exception {
        TestInvoices.invoice()
                .issuer("11222333000181", "ILUMINAÇÃO São João Ltda", "SP")
                .item("Lâmpada  LED", "85395200", "5102", 1000)
                .save(invoices);
        TestInvoices.invoice().item("Papel", "48025610", "5102", 1000).save(invoices);

        for (String query :
                new String[] {"lampada led", "LÂMPADA LED", "iluminacao sao joao", "Iluminação\u00a0 São"}) {
            mockMvc.perform(get("/api/invoices").param("q", query))
                    .andExpect(jsonPath("$.totalElements").value(1));
        }
        mockMvc.perform(get("/api/invoices").param("q", "a\0b").param("uf", "S\0P"))
                .andExpect(status().isOk());
    }

    @Test
    void invalidAddressesAndParametersAreExplainedInPortuguese() throws Exception {
        mockMvc.perform(get("/api/invoices").param("page", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Valor inválido em \"page\": abc"));
        mockMvc.perform(get("/api/dashboard").param("from", "2026-02-30"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Data inválida em \"from\": 2026-02-30 (use AAAA-MM-DD)"));
        for (String address : new String[] {"/api/invoices/abc", "/api/imports/abc", "/api/nada"}) {
            mockMvc.perform(get(address))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.detail").value("Endereço não encontrado."));
        }
    }
}
