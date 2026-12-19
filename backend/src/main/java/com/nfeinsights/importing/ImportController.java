package com.nfeinsights.importing;

import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/imports")
class ImportController {

    private final ImportService importService;
    private final ImportJobRepository jobs;
    private final ImportFileResultRepository results;

    ImportController(ImportService importService, ImportJobRepository jobs, ImportFileResultRepository results) {
        this.importService = importService;
        this.jobs = jobs;
        this.results = results;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    ResponseEntity<ImportJobResponse> upload(@RequestPart(name = "files", required = false) List<MultipartFile> files) {
        ImportJob job = importService.startUpload(files);
        return ResponseEntity.accepted()
                .location(URI.create("/api/imports/" + job.getId()))
                .body(ImportJobResponse.from(job));
    }

    @GetMapping("/{id}")
    ImportJobResponse get(@PathVariable UUID id) {
        return ImportJobResponse.from(find(id));
    }

    @GetMapping("/{id}/files")
    List<ImportFileResponse> files(@PathVariable UUID id) {
        find(id);
        return results.findByJobIdOrderByFileIndex(id).stream()
                .map(ImportFileResponse::from)
                .toList();
    }

    private ImportJob find(UUID id) {
        return jobs.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Importação não encontrada."));
    }
}
