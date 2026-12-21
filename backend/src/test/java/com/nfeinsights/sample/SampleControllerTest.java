package com.nfeinsights.sample;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.nfeinsights.importing.ImportJob;
import com.nfeinsights.importing.ImportJobRepository;
import com.nfeinsights.importing.ImportOrigin;
import com.nfeinsights.importing.ImportService;
import com.nfeinsights.importing.ImportStatus;
import com.nfeinsights.importing.ZipImportSource;
import com.nfeinsights.support.IntegrationTest;
import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;

class SampleControllerTest extends IntegrationTest {

    @Autowired
    private ImportJobRepository jobs;

    @Autowired
    private ImportService importService;

    @Test
    void sampleImportCreatesJob() throws Exception {
        String body = mockMvc.perform(post("/api/imports/sample"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.origin").value("SAMPLE"))
                .andExpect(jsonPath("$.totalFiles").value(300))
                .andReturn()
                .getResponse()
                .getContentAsString();

        ImportJob job = awaitCompletion(UUID.fromString(JsonPath.read(body, "$.id")));

        assertThat(job.getImportedCount()).isEqualTo(300);
        assertThat(jdbc.sql("SELECT COUNT(*) FROM invoice").query(Long.class).single())
                .isEqualTo(300);
    }

    @Test
    void demoZipHasNewDuplicateAndInvalidFiles(@TempDir Path dir) throws Exception {
        byte[] zip = mockMvc.perform(get("/api/samples/demo.zip"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/zip"))
                .andExpect(header().string(
                                "Content-Disposition", org.hamcrest.Matchers.containsString("nfe-insights-demo.zip")))
                .andReturn()
                .getResponse()
                .getContentAsByteArray();

        assertThat(entryNames(zip))
                .hasSize(45)
                .filteredOn(name -> name.startsWith("invalidas/"))
                .hasSize(3);

        Path file = Files.write(dir.resolve("demo.zip"), zip);
        ImportJob started =
                importService.start(ImportOrigin.UPLOAD, ZipImportSource.open(file, "demo.zip", 5_000_000, 100));
        ImportJob job = awaitCompletion(started.getId());
        assertThat(job.getImportedCount()).isEqualTo(40);
        assertThat(job.getDuplicateCount()).isEqualTo(2);
        assertThat(job.getInvalidCount()).isEqualTo(3);
    }

    private ImportJob awaitCompletion(UUID id) {
        await().atMost(Duration.ofSeconds(30))
                .until(() -> jobs.findById(id)
                        .map(j -> j.getStatus() == ImportStatus.COMPLETED)
                        .orElse(false));
        return jobs.findById(id).orElseThrow();
    }

    private static List<String> entryNames(byte[] zip) throws Exception {
        List<String> names = new ArrayList<>();
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(zip))) {
            for (ZipEntry entry; (entry = in.getNextEntry()) != null; ) {
                names.add(entry.getName());
            }
        }
        return names;
    }
}
