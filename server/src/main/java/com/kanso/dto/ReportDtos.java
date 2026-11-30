package com.kanso.dto;

import com.kanso.domain.Phase;
import com.kanso.domain.Priority;
import com.kanso.domain.Role;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** Shapes returned by the daily, weekly and monthly reports. */
public final class ReportDtos {

    private ReportDtos() {}

    /** A phase transition. from and to are Phase names. */
    public record Movement(Long jiraId, String jiraKey, String title, String from, String to, String by, Instant at) {}

    // ---------- daily ----------

    public record DailySummary(long updates, long jiraUpdated, long contributors, long completedItems, long openJira,
                               long blockedJira, long jiraWithoutUpdate) {}

    public record ActivityItem(Long jiraId, String jiraKey, String title, String author, Role role, String text,
                               Integer progressPercent) {}

    /** source is TRACKED (an open blocker record) or REPORTED (free text in that day's updates). */
    public record BlockerItem(String source, Long jiraId, String jiraKey, String title, String text, String reportedBy,
                              long ageDays) {}

    public record OpenTask(Long jiraId, String jiraKey, String title, Phase phase, Priority priority,
                           int progressPercent, String owner, LocalDate dueDate, boolean overdue,
                           boolean updatedOnDate, String nextSteps, LocalDate lastUpdate) {}

    public record DailyReport(LocalDate date, DailySummary summary, List<ActivityItem> completed,
                              List<BlockerItem> blockers, List<OpenTask> openTasks, List<Movement> movements) {}

    // ---------- weekly ----------

    public record WeeklySummary(long updates, long jiraWithActivity, long created, long completed, long pendingAtEnd,
                                long movedForward, long movedBackward, long blockedNow) {}

    public record MatrixCell(String from, String to, long count) {}

    public record DayActivity(LocalDate date, long updates, long completedItems, long movements) {}

    public record WeeklyJira(Long jiraId, String jiraKey, String title, String phaseAtStart, String phaseAtEnd,
                             Integer progressStart, Integer progressEnd, long updates, long openBlockers,
                             LocalDate lastUpdate) {}

    public record WeeklyReport(LocalDate weekStart, LocalDate weekEnd, WeeklySummary summary,
                               Map<String, Long> phaseAtStart, Map<String, Long> phaseAtEnd,
                               List<MatrixCell> movementMatrix, List<Movement> movements, List<DayActivity> days,
                               List<WeeklyJira> jiras) {}

    // ---------- monthly ----------

    public record MonthlySummary(long created, long closed, long carriedIn, long openAtEnd, double closureRate,
                                 double avgCycleDays, long updates, long activeContributors) {}

    public record WeekTrend(LocalDate weekStart, long created, long closed, long updates) {}

    public record MonthTrendPoint(String month, long created, long closed, long openAtEnd, double avgCycleDays,
                                  long updates) {}

    public record TeamMember(Long userId, String name, Role role, long assigned, long completed, double completionRate,
                             long updates, long activeDays, long blocked, long overdue) {}

    public record MonthlyReport(String month, MonthlySummary summary, Map<String, Long> closedByType,
                                List<WeekTrend> weeks, List<MonthTrendPoint> trend, List<TeamMember> team) {}
}
