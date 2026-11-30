package com.kanso.dto;

import com.kanso.domain.*;
import com.kanso.dto.Views.LatestUpdate;
import com.kanso.dto.Views.ProjectRef;
import com.kanso.dto.Views.UserRef;

import java.time.Instant;
import java.time.LocalDate;

public record JiraDto(
        Long id,
        String jiraKey,
        String title,
        String description,
        JiraType type,
        Priority priority,
        String sprint,
        String releaseName,
        String clientName,
        String businessInfo,
        Double estimationHours,
        Complexity complexity,
        Integer storyPoints,
        Phase phase,
        String month,
        String createdMonth,
        int carryForwardCount,
        ProjectRef project,
        UserRef assignedBa,
        UserRef assignedDeveloper,
        UserRef assignedTester,
        LocalDate dueDate,
        Instant createdAt,
        Instant completedAt,
        boolean overdue,
        long openPoints,
        long openBlockers,
        WorkStatus designStatus,
        String fsdLink,
        int designChangesCount,
        LocalDate designPlannedDate,
        LocalDate designActualDate,
        WorkStatus devStatus,
        CodeReviewStatus codeReviewStatus,
        int codeReviewRejections,
        int reopenCount,
        LocalDate devPlannedDate,
        LocalDate devActualDate,
        String technicalNotes,
        double loggedHours,
        TestStatus testCaseStatus,
        int testCompletionPercent,
        int defectCount,
        int uatDefects,
        int prodDefects,
        LocalDate testPlannedDate,
        LocalDate testActualDate,
        double testExecutionHours,
        int progressPercent,
        ValidationStatus businessValidationStatus,
        LatestUpdate latestUpdate) {

    public static boolean isOverdue(Jira j, LocalDate today) {
        return j.getDueDate() != null && j.getDueDate().isBefore(today) && !j.getPhase().isDone();
    }

    public static JiraDto of(Jira j, long openPoints, long openBlockers, LatestUpdate latest) {
        return new JiraDto(
                j.getId(), j.getJiraKey(), j.getTitle(), j.getDescription(), j.getType(), j.getPriority(),
                j.getSprint(), j.getReleaseName(), j.getClientName(), j.getBusinessInfo(), j.getEstimationHours(),
                j.getComplexity(), j.getStoryPoints(), j.getPhase(), j.getMonth(), j.getCreatedMonth(),
                j.getCarryForwardCount(), ProjectRef.of(j.getProject()), UserRef.of(j.getAssignedBa()),
                UserRef.of(j.getAssignedDeveloper()), UserRef.of(j.getAssignedTester()), j.getDueDate(),
                j.getCreatedAt(), j.getCompletedAt(), isOverdue(j, LocalDate.now()), openPoints, openBlockers,
                j.getDesignStatus(), j.getFsdLink(), j.getDesignChangesCount(), j.getDesignPlannedDate(),
                j.getDesignActualDate(), j.getDevStatus(), j.getCodeReviewStatus(), j.getCodeReviewRejections(),
                j.getReopenCount(), j.getDevPlannedDate(), j.getDevActualDate(), j.getTechnicalNotes(),
                j.getLoggedHours(), j.getTestCaseStatus(), j.getTestCompletionPercent(), j.getDefectCount(),
                j.getUatDefects(), j.getProdDefects(), j.getTestPlannedDate(), j.getTestActualDate(),
                j.getTestExecutionHours(), j.getProgressPercent(), j.getBusinessValidationStatus(), latest);
    }
}
