package com.kanso.web;

import com.kanso.dto.DashboardDtos.*;
import com.kanso.dto.Requests.CarryForward;
import com.kanso.dto.Views.CarryForwardResult;
import com.kanso.service.DashboardService;
import com.kanso.service.EscalationService;
import com.kanso.service.JiraService;
import com.kanso.service.ReportService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Dashboards, month transition, reports and admin operations. */
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class InsightsController {

    private final DashboardService dashboards;
    private final JiraService jiraService;
    private final ReportService reports;
    private final EscalationService escalations;

    @GetMapping("/dashboard/project")
    public ProjectDashboard project(@RequestParam(required = false) String month) {
        return dashboards.project(month);
    }

    @GetMapping("/dashboard/business-analysts")
    public List<BaStats> businessAnalysts(@RequestParam(required = false) String month) {
        return dashboards.businessAnalysts(month);
    }

    @GetMapping("/dashboard/developers")
    public List<DeveloperStats> developers(@RequestParam(required = false) String month) {
        return dashboards.developers(month);
    }

    @GetMapping("/dashboard/testers")
    public List<TesterStats> testers(@RequestParam(required = false) String month) {
        return dashboards.testers(month);
    }

    @GetMapping("/months")
    public List<String> months() {
        return jiraService.months();
    }

    @PostMapping("/months/carry-forward")
    @PreAuthorize("hasRole('ADMIN')")
    public CarryForwardResult carryForward(@Valid @RequestBody CarryForward req) {
        return jiraService.carryForward(req.fromMonth(), req.toMonth());
    }

    @GetMapping("/reports/jiras.csv")
    public ResponseEntity<byte[]> jirasCsv(@RequestParam(required = false) String month) {
        String name = "kanso-jiras" + (month == null || month.isBlank() ? "" : "-" + month) + ".csv";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(name).build().toString())
                .contentType(new MediaType("text", "csv", java.nio.charset.StandardCharsets.UTF_8))
                .body(reports.jirasCsv(month));
    }

    @PostMapping("/admin/escalations/run")
    @PreAuthorize("hasRole('ADMIN')")
    public EscalationService.Result runEscalations() {
        return escalations.run();
    }
}
