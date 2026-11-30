package com.kanso.service;

import com.kanso.domain.*;
import com.kanso.dto.JiraDto;
import com.kanso.dto.ReportDtos.*;
import com.kanso.repository.AuditLogRepository;
import com.kanso.repository.BlockerRepository;
import com.kanso.repository.JiraRepository;
import com.kanso.repository.UserRepository;
import com.kanso.repository.WorklogRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Daily, weekly and monthly reports. Everything is computed in memory from Jira, worklog and audit data, which is
 * fine for team-sized datasets. Historical phases are reconstructed from the audit trail (see {@link PhaseHistory}).
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ReportingService {

    private static final ZoneId ZONE = ZoneId.systemDefault();
    private static final int TREND_MONTHS = 6;
    private static final int MAX_OPEN_TASKS = 200;

    private final JiraRepository jiras;
    private final WorklogRepository worklogs;
    private final AuditLogRepository auditLogs;
    private final BlockerRepository blockers;
    private final UserRepository users;

    // ---------- daily ----------

    public DailyReport daily(LocalDate date) {
        LocalDate day = date == null ? LocalDate.now() : date;
        Instant from = start(day);
        Instant to = start(day.plusDays(1));
        List<Jira> all = jiras.findAll();
        Map<Long, Jira> byId = all.stream().collect(Collectors.toMap(Jira::getId, Function.identity()));
        List<WorklogEntry> entries = worklogs.findBetween(day, day);
        List<Jira> open = all.stream().filter(j -> !j.getPhase().isDone()).toList();
        Set<Long> updatedIds = entries.stream().map(e -> e.getJira().getId()).collect(Collectors.toSet());

        List<ActivityItem> completed = entries.stream()
                .filter(e -> e.getCompletedToday() != null)
                .map(e -> new ActivityItem(e.getJira().getId(), e.getJira().getJiraKey(), e.getJira().getTitle(),
                        e.getAuthor().getName(), e.getAuthorRole(), e.getCompletedToday(), e.getProgressPercent()))
                .toList();

        List<BlockerItem> blockerItems = new ArrayList<>();
        Set<String> tracked = new HashSet<>();
        for (Blocker b : blockers.findAllOpenWithJira()) {
            Jira j = b.getJira();
            if (j.getPhase().isDone()) {
                continue;
            }
            tracked.add(j.getId() + "|" + b.getDescription());
            blockerItems.add(new BlockerItem("TRACKED", j.getId(), j.getJiraKey(), j.getTitle(), b.getDescription(),
                    b.getRaisedBy() == null ? null : b.getRaisedBy().getName(),
                    Duration.between(b.getCreatedAt(), Instant.now()).toDays()));
        }
        for (WorklogEntry e : entries) {
            if (e.getBlockers() != null && !tracked.contains(e.getJira().getId() + "|" + e.getBlockers())) {
                blockerItems.add(new BlockerItem("REPORTED", e.getJira().getId(), e.getJira().getJiraKey(),
                        e.getJira().getTitle(), e.getBlockers(), e.getAuthor().getName(), 0));
            }
        }

        Map<Long, String> nextSteps = new HashMap<>();
        Map<Long, LocalDate> lastUpdate = new HashMap<>();
        for (WorklogEntry e : worklogs.findBetween(day.minusDays(30), day)) {
            lastUpdate.put(e.getJira().getId(), e.getEntryDate());
            if (e.getNextSteps() != null) {
                nextSteps.put(e.getJira().getId(), e.getNextSteps());
            }
        }
        LocalDate today = LocalDate.now();
        List<OpenTask> openTasks = open.stream()
                .sorted(Comparator.comparing((Jira j) -> !JiraDto.isOverdue(j, today))
                        .thenComparing(j -> -j.getPriority().ordinal())
                        .thenComparing(Jira::getDueDate, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(Jira::getJiraKey))
                .limit(MAX_OPEN_TASKS)
                .map(j -> new OpenTask(j.getId(), j.getJiraKey(), j.getTitle(), j.getPhase(), j.getPriority(),
                        j.getProgressPercent(), ownerOf(j), j.getDueDate(), JiraDto.isOverdue(j, today),
                        updatedIds.contains(j.getId()), nextSteps.get(j.getId()), lastUpdate.get(j.getId())))
                .toList();

        long blockedJira = blockerItems.stream().filter(b -> "TRACKED".equals(b.source()))
                .map(BlockerItem::jiraId).distinct().count();
        DailySummary summary = new DailySummary(entries.size(), updatedIds.size(), contributors(entries), completed.size(), open.size(),
                blockedJira, open.stream().filter(j -> !updatedIds.contains(j.getId())).count());
        return new DailyReport(day, summary, completed, blockerItems, openTasks,
                movements(auditLogs.findPhaseChangesBetween(from, to), byId));
    }

    // ---------- weekly ----------

    public WeeklyReport weekly(LocalDate date) {
        LocalDate anchor = date == null ? LocalDate.now() : date;
        LocalDate start = anchor.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        LocalDate end = start.plusDays(6);
        Instant from = start(start);
        Instant to = start(end.plusDays(1));

        List<Jira> all = jiras.findAll();
        Map<Long, Jira> byId = all.stream().collect(Collectors.toMap(Jira::getId, Function.identity()));
        PhaseHistory history = new PhaseHistory(auditLogs.findAllPhaseChanges());
        List<WorklogEntry> entries = worklogs.findBetween(start, end);
        List<AuditLog> moves = auditLogs.findPhaseChangesBetween(from, to);
        Map<Long, Long> openBlockers = openBlockerCounts();

        long forward = 0;
        long backward = 0;
        Map<String, Long> matrix = new HashMap<>();
        for (AuditLog a : moves) {
            Phase p1 = PhaseHistory.parse(a.getOldValue());
            Phase p2 = PhaseHistory.parse(a.getNewValue());
            if (p1 == null || p2 == null) {
                continue;
            }
            if (p2.isAfter(p1)) forward++;
            else backward++;
            matrix.merge(p1.name() + ">" + p2.name(), 1L, Long::sum);
        }
        List<MatrixCell> movementMatrix = matrix.entrySet().stream()
                .map(e -> new MatrixCell(e.getKey().split(">")[0], e.getKey().split(">")[1], e.getValue()))
                .sorted(Comparator.comparingLong(MatrixCell::count).reversed().thenComparing(MatrixCell::from))
                .toList();

        Set<Long> active = new HashSet<>();
        entries.forEach(e -> active.add(e.getJira().getId()));
        moves.forEach(a -> active.add(a.getJiraId()));

        List<DayActivity> days = new ArrayList<>();
        for (LocalDate d = start; !d.isAfter(end); d = d.plusDays(1)) {
            LocalDate day = d;
            days.add(new DayActivity(day,
                    entries.stream().filter(e -> e.getEntryDate().equals(day)).count(),
                    entries.stream().filter(e -> e.getEntryDate().equals(day) && e.getCompletedToday() != null).count(),
                    moves.stream().filter(a -> a.getCreatedAt().atZone(ZONE).toLocalDate().equals(day)).count()));
        }

        Map<Long, Integer> progressBefore = new HashMap<>();
        if (!active.isEmpty()) {
            for (WorklogEntry e : worklogs.findProgressBefore(start, active)) {
                progressBefore.putIfAbsent(e.getJira().getId(), e.getProgressPercent());
            }
        }
        List<WeeklyJira> weeklyJiras = new ArrayList<>();
        for (Long id : active) {
            Jira j = byId.get(id);
            if (j == null) {
                continue;
            }
            List<WorklogEntry> mine = entries.stream().filter(e -> e.getJira().getId().equals(id)).toList();
            Phase atStart = history.phaseAt(j, from);
            Phase atEnd = history.phaseAt(j, to);
            Integer progressEnd = mine.stream().filter(e -> e.getProgressPercent() != null)
                    .reduce((a, b) -> b).map(WorklogEntry::getProgressPercent).orElse(progressBefore.get(id));
            if (progressEnd == null && (atEnd == Phase.DEPLOYED || atEnd == Phase.CLOSED)) {
                // Finishing through a phase change records no percentage in the worklog.
                progressEnd = 100;
            }
            weeklyJiras.add(new WeeklyJira(id, j.getJiraKey(), j.getTitle(), atStart == null ? null : atStart.name(),
                    atEnd == null ? null : atEnd.name(), progressBefore.get(id), progressEnd, mine.size(),
                    openBlockers.getOrDefault(id, 0L),
                    mine.stream().map(WorklogEntry::getEntryDate).max(Comparator.naturalOrder()).orElse(null)));
        }
        weeklyJiras.sort(Comparator.comparingLong(WeeklyJira::updates).reversed().thenComparing(WeeklyJira::jiraKey));

        WeeklySummary summary = new WeeklySummary(entries.size(), active.size(),
                all.stream().filter(j -> within(j.getCreatedAt(), from, to)).count(),
                all.stream().filter(j -> j.getCompletedAt() != null && within(j.getCompletedAt(), from, to)).count(),
                all.stream().filter(j -> history.openAt(j, to)).count(), forward, backward,
                all.stream().filter(j -> !j.getPhase().isDone() && openBlockers.containsKey(j.getId())).count());
        return new WeeklyReport(start, end, summary, distribution(all, history, from), distribution(all, history, to),
                movementMatrix, movements(moves, byId), days, weeklyJiras);
    }

    // ---------- monthly ----------

    public MonthlyReport monthly(String month) {
        YearMonth ym = month == null || month.isBlank() ? YearMonth.now() : YearMonth.parse(month);
        List<Jira> all = jiras.findAll();
        PhaseHistory history = new PhaseHistory(auditLogs.findAllPhaseChanges());
        YearMonth first = ym.minusMonths(TREND_MONTHS - 1L);
        List<WorklogEntry> entries = worklogs.findBetween(first.atDay(1), ym.atEndOfMonth());

        Instant from = start(ym.atDay(1));
        Instant to = start(ym.plusMonths(1).atDay(1));
        List<Jira> closed = all.stream().filter(j -> j.getCompletedAt() != null && within(j.getCompletedAt(), from, to)).toList();
        long created = all.stream().filter(j -> within(j.getCreatedAt(), from, to)).count();
        long carriedIn = all.stream().filter(j -> history.openAt(j, from)).count();
        long openAtEnd = all.stream().filter(j -> history.openAt(j, to)).count();
        List<WorklogEntry> monthEntries = entries.stream().filter(e -> YearMonth.from(e.getEntryDate()).equals(ym)).toList();

        double workload = carriedIn + created;
        MonthlySummary summary = new MonthlySummary(created, closed.size(), carriedIn, openAtEnd,
                workload == 0 ? 0 : round(Math.min(100, closed.size() * 100.0 / workload)), avgCycleDays(closed),
                monthEntries.size(), contributors(monthEntries));

        Map<String, Long> closedByType = new LinkedHashMap<>();
        for (JiraType type : JiraType.values()) {
            closedByType.put(type.name(), closed.stream().filter(j -> j.getType() == type).count());
        }

        List<WeekTrend> weeks = new ArrayList<>();
        LocalDate cursor = ym.atDay(1).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        while (!cursor.isAfter(ym.atEndOfMonth())) {
            LocalDate weekFrom = cursor.isBefore(ym.atDay(1)) ? ym.atDay(1) : cursor;
            LocalDate weekTo = cursor.plusDays(6).isAfter(ym.atEndOfMonth()) ? ym.atEndOfMonth() : cursor.plusDays(6);
            Instant f = start(weekFrom);
            Instant t = start(weekTo.plusDays(1));
            weeks.add(new WeekTrend(weekFrom,
                    all.stream().filter(j -> within(j.getCreatedAt(), f, t)).count(),
                    all.stream().filter(j -> j.getCompletedAt() != null && within(j.getCompletedAt(), f, t)).count(),
                    monthEntries.stream().filter(e -> !e.getEntryDate().isBefore(weekFrom) && !e.getEntryDate().isAfter(weekTo)).count()));
            cursor = cursor.plusDays(7);
        }

        List<MonthTrendPoint> trend = new ArrayList<>();
        for (YearMonth m = first; !m.isAfter(ym); m = m.plusMonths(1)) {
            YearMonth current = m;
            Instant f = start(current.atDay(1));
            Instant t = start(current.plusMonths(1).atDay(1));
            List<Jira> closedInMonth = all.stream().filter(j -> j.getCompletedAt() != null && within(j.getCompletedAt(), f, t)).toList();
            trend.add(new MonthTrendPoint(current.toString(),
                    all.stream().filter(j -> within(j.getCreatedAt(), f, t)).count(), closedInMonth.size(),
                    all.stream().filter(j -> history.openAt(j, t)).count(), avgCycleDays(closedInMonth),
                    entries.stream().filter(e -> YearMonth.from(e.getEntryDate()).equals(current)).count()));
        }

        return new MonthlyReport(ym.toString(), summary, closedByType, weeks, trend,
                team(all, history, monthEntries, from, to));
    }

    /** People who posted updates; history brought in by an import is credited to nobody. */
    private static long contributors(List<WorklogEntry> entries) {
        return entries.stream().filter(e -> !e.isImported()).map(e -> e.getAuthor().getId()).distinct().count();
    }

    private List<TeamMember> team(List<Jira> all, PhaseHistory history, List<WorklogEntry> monthEntries, Instant from, Instant to) {
        Map<Long, Long> openBlockers = openBlockerCounts();
        LocalDate today = LocalDate.now();
        List<Jira> scope = all.stream()
                .filter(j -> !j.getCreatedAt().isAfter(to))
                .filter(j -> history.openAt(j, from) || within(j.getCreatedAt(), from, to)
                        || (j.getCompletedAt() != null && within(j.getCompletedAt(), from, to)))
                .toList();
        List<TeamMember> team = new ArrayList<>();
        for (User u : users.findAll()) {
            if (!u.canSignIn() || u.getRole() == Role.ADMIN || u.getRole() == Role.VIEWER) {
                continue;
            }
            List<Jira> mine = scope.stream().filter(j -> isAssigned(j, u)).toList();
            long completed = mine.stream().filter(j -> j.getCompletedAt() != null && within(j.getCompletedAt(), from, to)).count();
            List<WorklogEntry> posted = monthEntries.stream()
                    .filter(e -> !e.isImported() && e.getAuthor().getId().equals(u.getId())).toList();
            team.add(new TeamMember(u.getId(), u.getName(), u.getRole(), mine.size(), completed,
                    mine.isEmpty() ? 0 : round(completed * 100.0 / mine.size()), posted.size(),
                    posted.stream().map(WorklogEntry::getEntryDate).distinct().count(),
                    mine.stream().filter(j -> !j.getPhase().isDone() && openBlockers.containsKey(j.getId())).count(),
                    mine.stream().filter(j -> JiraDto.isOverdue(j, today)).count()));
        }
        team.sort(Comparator.comparing(TeamMember::role).thenComparing(TeamMember::name));
        return team;
    }

    // ---------- helpers ----------

    private Map<Long, Long> openBlockerCounts() {
        Map<Long, Long> counts = new HashMap<>();
        for (Blocker b : blockers.findAllOpenWithJira()) {
            counts.merge(b.getJira().getId(), 1L, Long::sum);
        }
        return counts;
    }

    private static List<Movement> movements(List<AuditLog> changes, Map<Long, Jira> byId) {
        return changes.stream().map(a -> {
            Jira j = byId.get(a.getJiraId());
            return new Movement(a.getJiraId(), a.getJiraKey(), j == null ? null : j.getTitle(), a.getOldValue(),
                    a.getNewValue(), a.getUserName(), a.getCreatedAt());
        }).toList();
    }

    private static Map<String, Long> distribution(List<Jira> all, PhaseHistory history, Instant at) {
        Map<String, Long> result = new LinkedHashMap<>();
        for (Phase phase : Phase.values()) {
            result.put(phase.name(), 0L);
        }
        for (Jira j : all) {
            Phase phase = history.phaseAt(j, at);
            if (phase != null) {
                result.merge(phase.name(), 1L, Long::sum);
            }
        }
        return result;
    }

    private static double avgCycleDays(List<Jira> closed) {
        return round(closed.stream()
                .mapToDouble(j -> Math.max(0, Duration.between(j.getCreatedAt(), j.getCompletedAt()).toMinutes() / 1440.0))
                .average().orElse(0));
    }

    private static boolean isAssigned(Jira j, User u) {
        User assigned = switch (u.getRole()) {
            case BUSINESS_ANALYST -> j.getAssignedBa();
            case DEVELOPER -> j.getAssignedDeveloper();
            case TESTER -> j.getAssignedTester();
            default -> null;
        };
        return assigned != null && assigned.getId().equals(u.getId());
    }

    private static String ownerOf(Jira j) {
        User owner = switch (j.getPhase()) {
            case DESIGN -> j.getAssignedBa();
            case DEVELOPMENT -> j.getAssignedDeveloper();
            case TESTING, UAT -> j.getAssignedTester();
            default -> null;
        };
        if (owner == null) {
            owner = j.getAssignedDeveloper() != null ? j.getAssignedDeveloper()
                    : j.getAssignedBa() != null ? j.getAssignedBa() : j.getAssignedTester();
        }
        return owner == null ? null : owner.getName();
    }

    private static Instant start(LocalDate day) {
        return day.atStartOfDay(ZONE).toInstant();
    }

    /** True when from <= instant < to. */
    private static boolean within(Instant instant, Instant from, Instant to) {
        return !instant.isBefore(from) && instant.isBefore(to);
    }

    private static double round(double value) {
        return Math.round(value * 10.0) / 10.0;
    }

    /**
     * Reconstructs the phase a Jira was in at a past instant: the "from" phase of the first transition after that
     * instant, or the current phase when nothing changed since.
     */
    private static final class PhaseHistory {
        private record Change(Instant at, Phase from) {}

        private final Map<Long, List<Change>> byJira = new HashMap<>();

        PhaseHistory(List<AuditLog> changes) {
            for (AuditLog a : changes) {
                Phase from = parse(a.getOldValue());
                if (a.getJiraId() != null && from != null && parse(a.getNewValue()) != null) {
                    byJira.computeIfAbsent(a.getJiraId(), k -> new ArrayList<>()).add(new Change(a.getCreatedAt(), from));
                }
            }
        }

        /** Null when the Jira did not exist yet. */
        Phase phaseAt(Jira j, Instant at) {
            if (j.getCreatedAt().isAfter(at)) {
                return null;
            }
            for (Change c : byJira.getOrDefault(j.getId(), List.of())) {
                if (c.at().isAfter(at)) {
                    return c.from();
                }
            }
            return j.getPhase();
        }

        boolean openAt(Jira j, Instant at) {
            Phase phase = phaseAt(j, at);
            return phase != null && !phase.isDone();
        }

        static Phase parse(String value) {
            try {
                return value == null ? null : Phase.valueOf(value);
            } catch (IllegalArgumentException e) {
                return null;
            }
        }
    }
}
