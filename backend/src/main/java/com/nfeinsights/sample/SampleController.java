package com.nfeinsights.sample;

import com.nfeinsights.importing.ImportFile;
import com.nfeinsights.importing.ImportJob;
import com.nfeinsights.importing.ImportJobResponse;
import com.nfeinsights.importing.ImportOrigin;
import com.nfeinsights.importing.ImportService;
import com.nfeinsights.importing.InMemoryImportSource;
import java.net.URI;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
class SampleController {

    static final long SAMPLE_SEED = 42;
    static final int SAMPLE_SIZE = 300;

    private final SampleDataGenerator generator;
    private final NfeXmlWriter writer;
    private final DemoZipBuilder demoZip;
    private final ImportService importService;
    private final Clock clock;

    SampleController(
            SampleDataGenerator generator,
            NfeXmlWriter writer,
            DemoZipBuilder demoZip,
            ImportService importService,
            Clock clock) {
        this.generator = generator;
        this.writer = writer;
        this.demoZip = demoZip;
        this.importService = importService;
        this.clock = clock;
    }

    /** Gera 300 NF-e fictícias e as importa pelo mesmo pipeline dos uploads (cada XML é escrito na sua vez). */
    @PostMapping("/api/imports/sample")
    ResponseEntity<ImportJobResponse> loadSample() {
        List<ImportFile> files = generator.generate(SAMPLE_SEED, SAMPLE_SIZE, LocalDate.now(clock)).stream()
                .map(note -> new ImportFile("exemplos/" + DemoZipBuilder.fileName(note), () -> writer.write(note)))
                .toList();
        ImportJob job = importService.start(ImportOrigin.SAMPLE, new InMemoryImportSource(files));
        return ResponseEntity.accepted()
                .location(URI.create("/api/imports/" + job.getId()))
                .body(ImportJobResponse.from(job));
    }

    @GetMapping("/api/samples/demo.zip")
    ResponseEntity<byte[]> demoZip() {
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("application/zip"))
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment()
                                .filename("nfe-insights-demo.zip")
                                .build()
                                .toString())
                .body(demoZip.build(LocalDate.now(clock)));
    }
}
