package com.kanso.web;

import com.kanso.dto.ImportDtos.ImportReport;
import com.kanso.service.importer.ImportService;
import jakarta.validation.constraints.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;

/** Bulk import of Jira tracking data from Excel or CSV (admin only). */
@RestController
@RequestMapping("/api/imports")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class ImportController {

    private final ImportService importService;

    /** With dryRun=true nothing is saved; the report shows what an import would do. */
    @PostMapping(value = "/jira", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ImportReport importJira(@RequestPart("file") MultipartFile file,
                                   @RequestParam(required = false) Long projectId,
                                   @RequestParam(required = false)
                                   @Pattern(regexp = "\\d{4}-(0[1-9]|1[0-2])", message = "must be formatted yyyy-MM") String month,
                                   @RequestParam(defaultValue = "false") boolean dryRun) {
        return importService.importJira(file, projectId, month, dryRun);
    }

    @GetMapping("/jira/template.csv")
    public ResponseEntity<byte[]> template() {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename("kanso-jira-import-template.csv").build().toString())
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(importService.template());
    }
}
