package com.nfeinsights.importing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.jayway.jsonpath.JsonPath;
import com.nfeinsights.nfe.AccessKey;
import com.nfeinsights.support.IntegrationTest;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

/** CNPJ com letras do arquivo à planilha: importar, repetir, buscar, filtrar, abrir e exportar. */
class AlphanumericCnpjTest extends IntegrationTest {

    private static final String NUMERIC = "34765120000100";
    private static final String NEW_COMPANY = "12ABC34501DE35";
    private static final String LETTERS_ONLY = "ABCDEFGH000195";
    private static final String NEW_BRANCH = "309572840B7K55";

    @Test
    void invoicesWithLettersInTheCnpjWorkFromImportToSpreadsheet() throws Exception {
        MockMultipartFile issuer = note("emitente.xml", NEW_COMPANY, "58290133000120");
        MockMultipartFile recipient = note("destinatario.xml", NUMERIC, NEW_BRANCH);
        MockMultipartFile both = note("ambos.xml", LETTERS_ONLY, NEW_BRANCH);

        importFiles(3, 0, issuer, recipient, both);
        importFiles(0, 3, issuer, recipient, both);

        mockMvc.perform(get("/api/filters"))
                .andExpect(jsonPath("$.suppliers.length()").value(3));
        String list = mockMvc.perform(get("/api/invoices").param("q", "12.abc.345/01de-35"))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].issuerDocument").value(NEW_COMPANY))
                .andReturn()
                .getResponse()
                .getContentAsString();
        mockMvc.perform(get("/api/invoices/{id}", JsonPath.<Integer>read(list, "$.content[0].id")))
                .andExpect(jsonPath("$.accessKey").value(key(NEW_COMPANY)))
                .andExpect(jsonPath("$.issuerDocument").value(NEW_COMPANY));
        mockMvc.perform(get("/api/dashboard").param("issuer", "AB.CDE.FGH/0001-95"))
                .andExpect(jsonPath("$.summary.invoiceCount").value(1))
                .andExpect(jsonPath("$.topSuppliers[0].document").value(LETTERS_ONLY));

        byte[] xlsx = mockMvc.perform(get("/api/export.xlsx").param("issuer", LETTERS_ONLY))
                .andReturn()
                .getResponse()
                .getContentAsByteArray();
        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(xlsx))) {
            assertThat(workbook.getSheet("Notas").getLastRowNum()).isEqualTo(1);
            Row row = workbook.getSheet("Notas").getRow(1);
            assertThat(row).extracting(Object::toString).contains(key(LETTERS_ONLY), LETTERS_ONLY, NEW_BRANCH);
        }
    }

    @Test
    void reportExplainsWhyACnpjWithLettersWasRefused() throws Exception {
        String wrongKey = key(NEW_COMPANY).substring(0, 43) + "0";
        String id = importFiles(
                0,
                0,
                note("minuscula.xml", NEW_COMPANY.toLowerCase(), NUMERIC),
                file("chave.xml", xml(NEW_COMPANY, NUMERIC).replace(key(NEW_COMPANY), wrongKey)),
                note("digito.xml", "12ABC34501DE36", NUMERIC));

        mockMvc.perform(get("/api/imports/{id}/files", id))
                .andExpect(jsonPath("$[0].message")
                        .value(
                                "Chave de acesso inválida: só o CNPJ (posições 7 a 18) aceita letras, sempre maiúsculas: "
                                        + key(NEW_COMPANY.toLowerCase())))
                .andExpect(jsonPath("$[1].message")
                        .value("Chave de acesso inválida: dígito verificador não confere (esperado 2)"))
                .andExpect(jsonPath("$[2].message")
                        .value("CNPJ inválido em emit: 12ABC34501DE36 (dígito verificador não confere: esperado 35)"));
    }

    private String importFiles(int imported, int duplicates, MockMultipartFile... files) throws Exception {
        var request = multipart("/api/imports");
        for (MockMultipartFile file : files) {
            request.file(file);
        }
        String id =
                JsonPath.read(mockMvc.perform(request).andReturn().getResponse().getContentAsString(), "$.id");
        await().atMost(Duration.ofSeconds(20))
                .untilAsserted(() -> mockMvc.perform(get("/api/imports/{id}", id))
                        .andExpect(jsonPath("$.status").value("COMPLETED"))
                        .andExpect(jsonPath("$.importedCount").value(imported))
                        .andExpect(jsonPath("$.duplicateCount").value(duplicates)));
        return id;
    }

    private static MockMultipartFile note(String name, String issuer, String recipient) {
        return file(name, xml(issuer, recipient));
    }

    private static MockMultipartFile file(String name, String xml) {
        return new MockMultipartFile("files", name, "application/xml", xml.getBytes(StandardCharsets.UTF_8));
    }

    private static String xml(String issuer, String recipient) {
        return new String(fixtureBytes("nfeproc-lucro-real.xml"), StandardCharsets.UTF_8)
                .replace(key(NUMERIC), key(issuer))
                .replace("<CNPJ>" + NUMERIC, "<CNPJ>" + issuer)
                .replace("<CNPJ>58290133000120", "<CNPJ>" + recipient);
    }

    private static String key(String issuer) {
        String body = "352603" + issuer + "55001000000123112345678";
        return body + AccessKey.checkDigit(body);
    }
}
