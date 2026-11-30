package com.kanso.dto;

import com.kanso.domain.*;
import jakarta.validation.constraints.*;

import java.time.LocalDate;

/** Inbound request bodies. */
public final class Requests {

    private Requests() {}

    public record Login(@NotBlank String email, @NotBlank String password) {}

    public record CreateUser(
            @NotBlank String name,
            @NotBlank @Email String email,
            @NotBlank @Size(min = 8, max = 72, message = "must be 8-72 characters") String password,
            @NotNull Role role) {}

    /** Role is not accepted here: self-registered users are always Viewers. */
    public record Register(
            @NotBlank @Size(max = 100) String name,
            @NotBlank @Email @Size(max = 255) String email,
            @NotBlank @Size(min = 8, max = 72, message = "must be 8-72 characters") String password) {}

    /** Null fields are left unchanged. Setting status ACTIVE approves a pending user. */
    public record UpdateUser(
            @Size(max = 100) String name,
            Role role,
            UserStatus status,
            @Size(min = 8, max = 72, message = "must be 8-72 characters") String password) {}

    public record CreateProject(@NotBlank String name, String description) {}

    /** Used for both create and update; fields left null on update are not changed. */
    public record JiraDetails(
            @NotBlank String jiraKey,
            @NotBlank String title,
            String description,
            JiraType type,
            Priority priority,
            String sprint,
            String releaseName,
            String clientName,
            String businessInfo,
            @PositiveOrZero Double estimationHours,
            Complexity complexity,
            @PositiveOrZero Integer storyPoints,
            @NotNull Long projectId,
            @Pattern(regexp = "\\d{4}-(0[1-9]|1[0-2])", message = "must be formatted yyyy-MM") String month,
            LocalDate dueDate,
            Long assignedBaId,
            Long assignedDeveloperId,
            Long assignedTesterId) {}

    public record Assignment(Long baId, Long developerId, Long testerId) {}

    public record DesignUpdate(
            WorkStatus designStatus,
            String fsdLink,
            @PositiveOrZero Integer designChangesCount,
            LocalDate designPlannedDate,
            LocalDate designActualDate) {}

    public record DevelopmentUpdate(
            WorkStatus devStatus,
            CodeReviewStatus codeReviewStatus,
            LocalDate devPlannedDate,
            LocalDate devActualDate,
            String technicalNotes) {}

    public record TestingUpdate(
            TestStatus testCaseStatus,
            @Min(0) @Max(100) Integer testCompletionPercent,
            @PositiveOrZero Integer defectCount,
            @PositiveOrZero Integer uatDefects,
            @PositiveOrZero Integer prodDefects,
            LocalDate testPlannedDate,
            LocalDate testActualDate,
            @PositiveOrZero Double testExecutionHours) {}

    public record Transition(@NotNull Phase targetPhase) {}

    public record ItemText(@NotBlank @Size(max = 2000) String description) {}

    public record TimeLog(@Positive @Max(24) double hours, LocalDate workDate, @Size(max = 1000) String note) {}

    public record CarryForward(
            @NotBlank @Pattern(regexp = "\\d{4}-(0[1-9]|1[0-2])") String fromMonth,
            @NotBlank @Pattern(regexp = "\\d{4}-(0[1-9]|1[0-2])") String toMonth) {}

    /** A daily update on a Jira. Every field is optional but at least one must be filled in. */
    public record WorklogInput(
            LocalDate entryDate,
            @Size(max = 2000) String completedToday,
            @Min(0) @Max(100) Integer progressPercent,
            @Size(max = 500) String statusNote,
            @Size(max = 2000) String nextSteps,
            @Size(max = 2000) String blockers,
            Boolean raiseBlocker,
            @Size(max = 2000) String testingActivities,
            TestStatus testingStatus,
            ValidationStatus validationStatus,
            @Size(max = 4000) String comments) {}

    /** Text-only correction of an update. Null leaves a field unchanged, blank clears it. */
    public record WorklogEdit(
            @Size(max = 2000) String completedToday,
            @Size(max = 500) String statusNote,
            @Size(max = 2000) String nextSteps,
            @Size(max = 2000) String blockers,
            @Size(max = 2000) String testingActivities,
            @Size(max = 4000) String comments) {}
}
