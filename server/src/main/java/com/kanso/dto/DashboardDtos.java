package com.kanso.dto;

import java.util.List;
import java.util.Map;

public final class DashboardDtos {

    private DashboardDtos() {}

    public record MonthTrend(String month, long created, long closed, long delayed) {}

    public record ProjectDashboard(
            long total,
            long completed,
            long inProgress,
            long blocked,
            long overdue,
            Map<String, Long> phaseDistribution,
            List<MonthTrend> monthlyTrend) {}

    public record BaStats(
            Long userId,
            String name,
            long assigned,
            long completed,
            double avgDesignDays,
            double openPointsPerJira,
            long fsdRevisions,
            long delayedDesigns,
            double efficiency) {}

    public record DeveloperStats(
            Long userId,
            String name,
            long assigned,
            long completed,
            double avgDevelopmentDays,
            long reopened,
            long codeReviewRejections,
            long blocked,
            long assignedStoryPoints,
            long completedStoryPoints,
            double loggedHours,
            double performance) {}

    public record TesterStats(
            Long userId,
            String name,
            long assigned,
            long tested,
            long defects,
            long uatDefects,
            long productionDefects,
            double testCoverage,
            double executionHours) {}
}
