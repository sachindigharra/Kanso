package com.kanso.web;

import com.kanso.dto.ReportDtos.DailyReport;
import com.kanso.dto.ReportDtos.MonthlyReport;
import com.kanso.dto.ReportDtos.WeeklyReport;
import com.kanso.service.ReportingService;
import jakarta.validation.constraints.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

/** Daily, weekly and monthly views. Readable by every signed-in user. */
@RestController
@RequestMapping("/api/reports")
@RequiredArgsConstructor
public class ReportsController {

    private final ReportingService reports;

    @GetMapping("/daily")
    public DailyReport daily(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return reports.daily(date);
    }

    /** Any date in the week; the report covers Monday to Sunday. */
    @GetMapping("/weekly")
    public WeeklyReport weekly(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return reports.weekly(date);
    }

    @GetMapping("/monthly")
    public MonthlyReport monthly(@RequestParam(required = false)
                                 @Pattern(regexp = "\\d{4}-(0[1-9]|1[0-2])", message = "must be formatted yyyy-MM") String month) {
        return reports.monthly(month);
    }
}
