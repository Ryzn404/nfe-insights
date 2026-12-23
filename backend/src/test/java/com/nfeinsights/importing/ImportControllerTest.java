package com.nfeinsights.importing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.nfeinsights.support.IntegrationTest;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.servlet.autoconfigure.MultipartProperties;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.util.unit.DataSize;

class ImportControllerTest extends IntegrationTest {

    @Autowired
    private ImportJobRepository jobs;

    @Autowired
    private ImportService importService;

    @Test
    void uploadReturns202AndJobCompletes() throws Exception {
        String body = mockMvc.perform(multipart("/api/imports").file(xml("nota.xml", "nfeproc-lucro-real.xml")))
                .andExpect(status().isAccepted())
                .andExpect(header().string("Location", containsString("/api/imports/")))
                .andExpect(jsonPath("$.totalFiles").value(1))
                .andReturn()
                .getResponse()
                .getContentAsString();
        String id = JsonPath.read(body, "$.id");

        awaitCompletion(id);

        mockMvc.perform(get("/api/imports/{id}", id))
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.importedCount").value(1))
                .andExpect(jsonPath("$.processedFiles").value(1));
        mockMvc.perform(get("/api/imports/{id}/files", id))
                .andExpect(jsonPath("$[0].fileName").value("nota.xml"))
                .andExpect(jsonPath("$[0].outcome").value("IMPORTED"))
                .andExpect(jsonPath("$[0].invoiceId").isNumber());
    }

    @Test
    void zipUploadReportsEachEntry() throws Exception {
        MockMultipartFile zip = new MockMultipartFile(
                "files",
                "notas.zip",
                "application/zip",
                zipOf(
                        "lucro-real.xml",
                        fixtureBytes("nfeproc-lucro-real.xml"),
                        "simples.xml",
                        fixtureBytes("nfe-sem-proc-simples.xml"),
                        "leia-me.txt",
                        "oi".getBytes()));

        String body = mockMvc.perform(multipart("/api/imports").file(zip))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.totalFiles").value(3))
                .andReturn()
                .getResponse()
                .getContentAsString();
        String id = JsonPath.read(body, "$.id");
        awaitCompletion(id);

        mockMvc.perform(get("/api/imports/{id}", id))
                .andExpect(jsonPath("$.importedCount").value(2))
                .andExpect(jsonPath("$.invalidCount").value(1));
        mockMvc.perform(get("/api/imports/{id}/files", id))
                .andExpect(jsonPath("$[2].fileName").value("notas.zip/leia-me.txt"))
                .andExpect(jsonPath("$[2].message").value(containsString("não é .xml")));
    }

    @Test
    void rejectsEmptyUpload() throws Exception {
        mockMvc.perform(multipart("/api/imports"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(containsString("Nenhum arquivo")));
    }

    @Test
    void rejectsMoreThanMaxFiles() throws Exception {
        var request = multipart("/api/imports");
        for (int i = 0; i < 6; i++) {
            request.file(xml("nota-" + i + ".xml", "nfe-sem-proc-simples.xml"));
        }

        mockMvc.perform(request)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(containsString("limite é 5")));
        assertThat(jobs.count()).isZero();
    }

    @Test
    void rejectsCorruptedZip() throws Exception {
        MockMultipartFile zip = new MockMultipartFile("files", "notas.zip", "application/zip", "não é zip".getBytes());

        mockMvc.perform(multipart("/api/imports").file(zip))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(containsString("notas.zip")));
    }

    @Test
    void unknownJobIs404() throws Exception {
        mockMvc.perform(get("/api/imports/{id}", UUID.randomUUID())).andExpect(status().isNotFound());
    }

    @Test
    void interruptedJobsAreMarkedFailedOnStartup() {
        ImportJob stale = jobs.save(ImportJob.queued(ImportOrigin.UPLOAD, 10, Instant.now()));

        importService.failInterruptedJobs();

        ImportJob reloaded = jobs.findById(stale.getId()).orElseThrow();
        assertThat(reloaded.getStatus()).isEqualTo(ImportStatus.FAILED);
        assertThat(reloaded.getFailureMessage()).contains("reiniciado");
    }

    private void awaitCompletion(String id) {
        await().atMost(Duration.ofSeconds(15))
                .until(() -> jobs.findById(UUID.fromString(id))
                        .map(job -> job.getStatus() == ImportStatus.COMPLETED)
                        .orElse(false));
    }

    private static MockMultipartFile xml(String name, String fixture) {
        return new MockMultipartFile("files", name, "text/xml", fixtureBytes(fixture));
    }

    private static byte[] zipOf(Object... namesAndContents) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            for (int i = 0; i < namesAndContents.length; i += 2) {
                zip.putNextEntry(new ZipEntry((String) namesAndContents[i]));
                zip.write((byte[]) namesAndContents[i + 1]);
                zip.closeEntry();
            }
        }
        return bytes.toByteArray();
    }

    @Test
    void anUploadOfExactlyTheLimitFitsWithItsHeaders(@Autowired MultipartProperties multipart) {
        // 2.000 arquivos levam uns 400 KB só de cabeçalhos, que contam no tamanho do envio.
        assertThat(multipart.getMaxFileSize()).isEqualTo(DataSize.ofMegabytes(50));
        assertThat(multipart.getMaxRequestSize()).isGreaterThanOrEqualTo(DataSize.ofMegabytes(51));
    }
}
