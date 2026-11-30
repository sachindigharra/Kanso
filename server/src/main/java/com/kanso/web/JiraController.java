package com.kanso.web;

import com.kanso.domain.DocType;
import com.kanso.domain.Phase;
import com.kanso.dto.JiraDto;
import com.kanso.dto.Requests.*;
import com.kanso.dto.Views.*;
import com.kanso.service.JiraItemService;
import com.kanso.service.JiraService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class JiraController {

    private static final String ADMIN = "hasRole('ADMIN')";
    private static final String BA = "hasAnyRole('ADMIN','BUSINESS_ANALYST')";
    private static final String DEV = "hasAnyRole('ADMIN','DEVELOPER')";
    private static final String TESTER = "hasAnyRole('ADMIN','TESTER')";
    private static final String CONTRIBUTOR = "hasAnyRole('ADMIN','BUSINESS_ANALYST','DEVELOPER','TESTER')";

    private final JiraService jiraService;
    private final JiraItemService items;

    // ---------- jira ----------

    @GetMapping("/jiras")
    public List<JiraDto> search(@RequestParam(required = false) String month,
                                @RequestParam(required = false) Phase phase,
                                @RequestParam(required = false) Long projectId,
                                @RequestParam(required = false, name = "q") String text,
                                @RequestParam(defaultValue = "false") boolean mine) {
        return jiraService.search(month, phase, projectId, text, mine);
    }

    @GetMapping("/jiras/{id}")
    public JiraDto get(@PathVariable Long id) {
        return jiraService.get(id);
    }

    @PostMapping("/jiras")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(ADMIN)
    public JiraDto create(@Valid @RequestBody JiraDetails req) {
        return jiraService.create(req);
    }

    @PutMapping("/jiras/{id}")
    @PreAuthorize(ADMIN)
    public JiraDto update(@PathVariable Long id, @Valid @RequestBody JiraDetails req) {
        return jiraService.update(id, req);
    }

    @PutMapping("/jiras/{id}/assignment")
    @PreAuthorize(ADMIN)
    public JiraDto assign(@PathVariable Long id, @RequestBody Assignment req) {
        return jiraService.assign(id, req);
    }

    @PutMapping("/jiras/{id}/design")
    @PreAuthorize(BA)
    public JiraDto design(@PathVariable Long id, @Valid @RequestBody DesignUpdate req) {
        return jiraService.updateDesign(id, req);
    }

    @PutMapping("/jiras/{id}/development")
    @PreAuthorize(DEV)
    public JiraDto development(@PathVariable Long id, @Valid @RequestBody DevelopmentUpdate req) {
        return jiraService.updateDevelopment(id, req);
    }

    @PutMapping("/jiras/{id}/testing")
    @PreAuthorize(TESTER)
    public JiraDto testing(@PathVariable Long id, @Valid @RequestBody TestingUpdate req) {
        return jiraService.updateTesting(id, req);
    }

    @PostMapping("/jiras/{id}/transition")
    @PreAuthorize(CONTRIBUTOR)
    public JiraDto transition(@PathVariable Long id, @Valid @RequestBody Transition req) {
        return jiraService.transition(id, req.targetPhase());
    }

    @GetMapping("/jiras/{id}/audit")
    public List<AuditView> audit(@PathVariable Long id) {
        return items.auditTrail(id);
    }

    // ---------- open points ----------

    @GetMapping("/jiras/{id}/open-points")
    public List<ItemView> openPoints(@PathVariable Long id) {
        return items.listOpenPoints(id);
    }

    @PostMapping("/jiras/{id}/open-points")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(BA)
    public ItemView addOpenPoint(@PathVariable Long id, @Valid @RequestBody ItemText req) {
        return items.addOpenPoint(id, req.description());
    }

    @PostMapping("/jiras/{id}/open-points/{pointId}/resolve")
    @PreAuthorize(BA)
    public void resolveOpenPoint(@PathVariable Long id, @PathVariable Long pointId) {
        items.resolveOpenPoint(id, pointId);
    }

    // ---------- blockers ----------

    @GetMapping("/jiras/{id}/blockers")
    public List<ItemView> blockers(@PathVariable Long id) {
        return items.listBlockers(id);
    }

    @PostMapping("/jiras/{id}/blockers")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(CONTRIBUTOR)
    public ItemView addBlocker(@PathVariable Long id, @Valid @RequestBody ItemText req) {
        return items.addBlocker(id, req.description());
    }

    @PostMapping("/jiras/{id}/blockers/{blockerId}/resolve")
    @PreAuthorize(CONTRIBUTOR)
    public void resolveBlocker(@PathVariable Long id, @PathVariable Long blockerId) {
        items.resolveBlocker(id, blockerId);
    }

    // ---------- documents ----------

    @GetMapping("/jiras/{id}/documents")
    public List<DocumentView> documents(@PathVariable Long id) {
        return items.listDocuments(id);
    }

    @PostMapping(value = "/jiras/{id}/documents", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(CONTRIBUTOR)
    public DocumentView addDocument(@PathVariable Long id,
                                    @RequestParam DocType docType,
                                    @RequestParam(required = false) String name,
                                    @RequestParam(required = false) String link,
                                    @RequestPart(required = false) MultipartFile file) {
        return items.addDocument(id, docType, name, link, file);
    }

    @GetMapping("/documents/{documentId}/download")
    public ResponseEntity<org.springframework.core.io.Resource> download(@PathVariable Long documentId) {
        JiraItemService.Download download = items.download(documentId);
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename(download.fileName(), StandardCharsets.UTF_8).build();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .header("X-Content-Type-Options", "nosniff")
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(download.resource());
    }

    // ---------- time tracking ----------

    @GetMapping("/jiras/{id}/time")
    public List<TimeEntryView> time(@PathVariable Long id) {
        return items.listTime(id);
    }

    @PostMapping("/jiras/{id}/time")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(DEV)
    public TimeEntryView logTime(@PathVariable Long id, @Valid @RequestBody TimeLog req) {
        return items.logTime(id, req.hours(), req.workDate(), req.note());
    }
}
