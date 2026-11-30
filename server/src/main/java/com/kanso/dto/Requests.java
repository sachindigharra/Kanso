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
            @NotBlank @Size(min = 8, message = "must be at least 8 characters") String password,
            @NotNull Role role) {}

    public record UpdateUser(String name, Role role, Boolean active, @Size(min = 8) String password) {}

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
}
