package com.kanso.service;

import com.kanso.domain.*;
import com.kanso.dto.DashboardDtos.*;
import com.kanso.dto.JiraDto;
import com.kanso.repository.BlockerRepository;
import com.kanso.repository.JiraRepository;
import com.kanso.repository.OpenPointRepository;
import com.kanso.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.function.Function;
import java.util.function.Predicate;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class DashboardService {

    private final JiraRepository jiras;
    private final BlockerRepository blockers;
    private final OpenPointRepository openPoints;
    private final UserRepository users;

    public ProjectDashboard project(String month) {
        List<Jira> scope = scope(month);
        Set<Long> blocked = blockedIds();
        LocalDate today = LocalDate.now();

        long completed = scope.stream().filter(j -> j.getPhase().isDone()).count();
        long blockedCount = scope.stream().filter(j -> !j.getPhase().isDone() && blocked.contains(j.getId())).count();
        long overdue = scope.stream().filter(j -> JiraDto.isOverdue(j, today)).count();

        Map<String, Long> distribution = new LinkedHashMap<>();
        for (Phase phase : Phase.values()) {
            distribution.put(phase.name(), scope.stream().filter(j -> j.getPhase() == phase).count());
        }
        return new ProjectDashboard(scope.size(), completed, scope.size() - completed, blockedCount, overdue,
                distribution, monthlyTrend(today));
    }

    public List<BaStats> businessAnalysts(String month) {
        List<Jira> scope = scope(month);
        Map<Long, Long> pointsRaised = toMap(openPoints.countAllGroupedByJira());
        LocalDate today = LocalDate.now();
        return users.findByRoleAndActiveTrue(Role.BUSINESS_ANALYST).stream().map(u -> {
            List<Jira> mine = scope.stream().filter(j -> is(j.getAssignedBa(), u)).toList();
            long completed = count(mine, j -> j.getDesignStatus() == WorkStatus.COMPLETED || j.getPhase().isAfter(Phase.DESIGN));
            double avgDays = average(mine.stream().filter(j -> j.getDesignActualDate() != null)
                    .map(j -> (double) Math.max(0, ChronoUnit.DAYS.between(toDate(j.getCreatedAt()), j.getDesignActualDate()))).toList());
            long points = mine.stream().mapToLong(j -> pointsRaised.getOrDefault(j.getId(), 0L)).sum();
            long delayed = count(mine, j -> j.getDesignPlannedDate() != null && (j.getDesignActualDate() != null
                    ? j.getDesignActualDate().isAfter(j.getDesignPlannedDate())
                    : j.getDesignPlannedDate().isBefore(today)));
            return new BaStats(u.getId(), u.getName(), mine.size(), completed, round(avgDays),
                    mine.isEmpty() ? 0 : round((double) points / mine.size()),
                    mine.stream().mapToLong(Jira::getDesignChangesCount).sum(), delayed, percent(completed, mine.size()));
        }).toList();
    }

    public List<DeveloperStats> developers(String month) {
        List<Jira> scope = scope(month);
        Set<Long> blocked = blockedIds();
        return users.findByRoleAndActiveTrue(Role.DEVELOPER).stream().map(u -> {
            List<Jira> mine = scope.stream().filter(j -> is(j.getAssignedDeveloper(), u)).toList();
            Predicate<Jira> done = j -> j.getDevStatus() == WorkStatus.COMPLETED || j.getPhase().isAfter(Phase.DEVELOPMENT);
            long completed = count(mine, done);
            double avgDays = average(mine.stream().filter(j -> j.getDevActualDate() != null).map(j -> {
                LocalDate start = j.getDesignActualDate() != null ? j.getDesignActualDate() : toDate(j.getCreatedAt());
                return (double) Math.max(0, ChronoUnit.DAYS.between(start, j.getDevActualDate()));
            }).toList());
            long assignedPoints = mine.stream().mapToLong(j -> j.getStoryPoints() == null ? 0 : j.getStoryPoints()).sum();
            long completedPoints = mine.stream().filter(done)
                    .mapToLong(j -> j.getStoryPoints() == null ? 0 : j.getStoryPoints()).sum();
            return new DeveloperStats(u.getId(), u.getName(), mine.size(), completed, round(avgDays),
                    mine.stream().mapToLong(Jira::getReopenCount).sum(),
                    mine.stream().mapToLong(Jira::getCodeReviewRejections).sum(),
                    count(mine, j -> !j.getPhase().isDone() && blocked.contains(j.getId())),
                    assignedPoints, completedPoints,
                    round(mine.stream().mapToDouble(Jira::getLoggedHours).sum()),
                    percent(completedPoints, assignedPoints));
        }).toList();
    }

    public List<TesterStats> testers(String month) {
        List<Jira> scope = scope(month);
        return users.findByRoleAndActiveTrue(Role.TESTER).stream().map(u -> {
            List<Jira> mine = scope.stream().filter(j -> is(j.getAssignedTester(), u)).toList();
            List<Jira> tested = mine.stream().filter(j -> j.getTestCaseStatus() != TestStatus.NOT_STARTED).toList();
            return new TesterStats(u.getId(), u.getName(), mine.size(), tested.size(),
                    mine.stream().mapToLong(Jira::getDefectCount).sum(),
                    mine.stream().mapToLong(Jira::getUatDefects).sum(),
                    mine.stream().mapToLong(Jira::getProdDefects).sum(),
                    round(average(tested.stream().map(j -> (double) j.getTestCompletionPercent()).toList())),
                    round(mine.stream().mapToDouble(Jira::getTestExecutionHours).sum()));
        }).toList();
    }

    // ---------- helpers ----------

    private List<MonthTrend> monthlyTrend(LocalDate today) {
        TreeMap<String, long[]> months = new TreeMap<>();
        for (Jira j : jiras.findAll()) {
            months.computeIfAbsent(j.getCreatedMonth(), k -> new long[3])[0]++;
            if (j.getCompletedAt() != null) {
                String closedMonth = YearMonth.from(j.getCompletedAt().atZone(ZoneId.systemDefault())).toString();
                months.computeIfAbsent(closedMonth, k -> new long[3])[1]++;
            }
            if (j.getCarryForwardCount() > 0 || JiraDto.isOverdue(j, today)) {
                months.computeIfAbsent(j.getCreatedMonth(), k -> new long[3])[2]++;
            }
        }
        return months.entrySet().stream()
                .map(e -> new MonthTrend(e.getKey(), e.getValue()[0], e.getValue()[1], e.getValue()[2]))
                .toList();
    }

    private List<Jira> scope(String month) {
        return month == null || month.isBlank() ? jiras.findAll() : jiras.findByMonth(month);
    }

    private Set<Long> blockedIds() {
        return new HashSet<>(toMap(blockers.countOpenGroupedByJira()).keySet());
    }

    private static boolean is(User assigned, User user) {
        return assigned != null && assigned.getId().equals(user.getId());
    }

    private static long count(List<Jira> list, Predicate<Jira> predicate) {
        return list.stream().filter(predicate).count();
    }

    private static LocalDate toDate(Instant instant) {
        return LocalDate.ofInstant(instant, ZoneId.systemDefault());
    }

    private static double average(List<Double> values) {
        return values.isEmpty() ? 0 : values.stream().mapToDouble(Double::doubleValue).average().orElse(0);
    }

    private static double percent(long part, long whole) {
        return whole == 0 ? 0 : round(part * 100.0 / whole);
    }

    private static double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    private static Map<Long, Long> toMap(List<Object[]> rows) {
        Map<Long, Long> map = new HashMap<>();
        for (Object[] row : rows) {
            map.put((Long) row[0], (Long) row[1]);
        }
        return map;
    }
}
