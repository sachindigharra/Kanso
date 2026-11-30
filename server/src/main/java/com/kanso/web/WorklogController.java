package com.kanso.web;

import com.kanso.dto.Requests.WorklogEdit;
import com.kanso.dto.Requests.WorklogInput;
import com.kanso.dto.Views.TimelineItem;
import com.kanso.dto.Views.WorklogView;
import com.kanso.service.WorklogService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class WorklogController {

    private static final String CONTRIBUTOR = "hasAnyRole('ADMIN','BUSINESS_ANALYST','DEVELOPER','TESTER')";

    private final WorklogService worklogs;

    @GetMapping("/jiras/{id}/worklogs")
    public List<WorklogView> list(@PathVariable Long id) {
        return worklogs.list(id);
    }

    @GetMapping("/jiras/{id}/timeline")
    public List<TimelineItem> timeline(@PathVariable Long id) {
        return worklogs.timeline(id);
    }

    @PostMapping("/jiras/{id}/worklogs")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(CONTRIBUTOR)
    public WorklogView add(@PathVariable Long id, @Valid @RequestBody WorklogInput req) {
        return worklogs.add(id, req);
    }

    @PutMapping("/worklogs/{id}")
    @PreAuthorize(CONTRIBUTOR)
    public WorklogView edit(@PathVariable Long id, @Valid @RequestBody WorklogEdit req) {
        return worklogs.edit(id, req);
    }

    @DeleteMapping("/worklogs/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('ADMIN')")
    public void delete(@PathVariable Long id) {
        worklogs.delete(id);
    }

    @GetMapping("/worklogs/recent")
    public List<WorklogView> recent(@RequestParam(defaultValue = "15") int limit) {
        return worklogs.recent(limit);
    }
}
