package com.kanso.service;

import com.kanso.domain.Jira;
import com.kanso.repository.JiraRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ReportService {

    private static final String BOM = "\uFEFF";
    private static final List<String> HEADERS = List.of(
            "Jira", "Title", "Type", "Priority", "Phase", "Month", "Project", "Client", "Sprint", "Release",
            "BA", "Developer", "Tester", "Due date", "Story points", "Estimation (h)", "Logged (h)",
            "Design status", "Dev status", "Code review", "Test status", "Test completion %", "Defects",
            "UAT defects", "Prod defects", "Carried forward");

    private final JiraRepository jiras;

    /** CSV with a UTF-8 BOM so Excel opens it with the right encoding. */
    public byte[] jirasCsv(String month) {
        List<Jira> list = month == null || month.isBlank() ? jiras.findAll() : jiras.findByMonth(month);
        StringBuilder csv = new StringBuilder(BOM).append(String.join(",", HEADERS)).append("\r\n");
        for (Jira j : list) {
            csv.append(row(
                    j.getJiraKey(), j.getTitle(), j.getType(), j.getPriority(), j.getPhase(), j.getMonth(),
                    j.getProject().getName(), j.getClientName(), j.getSprint(), j.getReleaseName(),
                    name(j.getAssignedBa()), name(j.getAssignedDeveloper()), name(j.getAssignedTester()),
                    j.getDueDate(), j.getStoryPoints(), j.getEstimationHours(), j.getLoggedHours(),
                    j.getDesignStatus(), j.getDevStatus(), j.getCodeReviewStatus(), j.getTestCaseStatus(),
                    j.getTestCompletionPercent(), j.getDefectCount(), j.getUatDefects(), j.getProdDefects(),
                    j.getCarryForwardCount())).append("\r\n");
        }
        return csv.toString().getBytes(StandardCharsets.UTF_8);
    }

    private static String name(com.kanso.domain.User user) {
        return user == null ? "" : user.getName();
    }

    private static String row(Object... values) {
        return java.util.Arrays.stream(values).map(ReportService::cell).collect(Collectors.joining(","));
    }

    /** Quotes every cell and neutralises spreadsheet formulas (CSV injection). */
    private static String cell(Object value) {
        String text = value == null ? "" : String.valueOf(value);
        if (!text.isEmpty() && "=+-@\t\r".indexOf(text.charAt(0)) >= 0) {
            text = "'" + text;
        }
        return "\"" + text.replace("\"", "\"\"") + "\"";
    }
}
