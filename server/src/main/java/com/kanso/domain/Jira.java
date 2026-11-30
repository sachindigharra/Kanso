package com.kanso.domain;

import jakarta.persistence.*;
import org.hibernate.annotations.ColumnDefault;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "jiras")
@Getter
@Setter
@NoArgsConstructor
public class Jira {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "jira_key", nullable = false, unique = true)
    private String jiraKey;

    @Column(nullable = false)
    private String title;

    @Column(length = 4000)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "jira_type", nullable = false)
    private JiraType type = JiraType.TASK;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Priority priority = Priority.MEDIUM;

    private String sprint;

    @Column(name = "release_name")
    private String releaseName;

    @Column(name = "client_name")
    private String clientName;

    @Column(name = "business_info", length = 4000)
    private String businessInfo;

    @Column(name = "estimation_hours")
    private Double estimationHours;

    @Enumerated(EnumType.STRING)
    private Complexity complexity = Complexity.MEDIUM;

    @Column(name = "story_points")
    private Integer storyPoints;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Phase phase = Phase.DESIGN;

    /** Month the Jira is currently tracked in, formatted yyyy-MM. */
    @Column(name = "work_month", nullable = false)
    private String month;

    @Column(name = "created_month", nullable = false)
    private String createdMonth;

    @Column(name = "carry_forward_count", nullable = false)
    private int carryForwardCount;

    @ManyToOne(optional = false)
    @JoinColumn(name = "project_id")
    private Project project;

    @ManyToOne
    @JoinColumn(name = "assigned_ba_id")
    private User assignedBa;

    @ManyToOne
    @JoinColumn(name = "assigned_developer_id")
    private User assignedDeveloper;

    @ManyToOne
    @JoinColumn(name = "assigned_tester_id")
    private User assignedTester;

    @Column(name = "due_date")
    private LocalDate dueDate;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "completed_at")
    private Instant completedAt;

    /** Overall completion (0-100), kept current by worklog updates and imports. */
    @Column(name = "progress_percent", nullable = false)
    @ColumnDefault("0")
    private int progressPercent;

    @Enumerated(EnumType.STRING)
    @Column(name = "business_validation_status", nullable = false)
    @ColumnDefault("'NOT_STARTED'")
    private ValidationStatus businessValidationStatus = ValidationStatus.NOT_STARTED;

    // ---- Business analyst section ----
    @Enumerated(EnumType.STRING)
    @Column(name = "design_status", nullable = false)
    private WorkStatus designStatus = WorkStatus.NOT_STARTED;

    @Column(name = "fsd_link", length = 1000)
    private String fsdLink;

    @Column(name = "design_changes_count", nullable = false)
    private int designChangesCount;

    @Column(name = "design_planned_date")
    private LocalDate designPlannedDate;

    @Column(name = "design_actual_date")
    private LocalDate designActualDate;

    // ---- Developer section ----
    @Enumerated(EnumType.STRING)
    @Column(name = "dev_status", nullable = false)
    private WorkStatus devStatus = WorkStatus.NOT_STARTED;

    @Enumerated(EnumType.STRING)
    @Column(name = "code_review_status", nullable = false)
    private CodeReviewStatus codeReviewStatus = CodeReviewStatus.PENDING;

    @Column(name = "code_review_rejections", nullable = false)
    private int codeReviewRejections;

    @Column(name = "reopen_count", nullable = false)
    private int reopenCount;

    @Column(name = "dev_planned_date")
    private LocalDate devPlannedDate;

    @Column(name = "dev_actual_date")
    private LocalDate devActualDate;

    @Column(name = "technical_notes", length = 4000)
    private String technicalNotes;

    @Column(name = "logged_hours", nullable = false)
    private double loggedHours;

    // ---- Tester section ----
    @Enumerated(EnumType.STRING)
    @Column(name = "test_case_status", nullable = false)
    private TestStatus testCaseStatus = TestStatus.NOT_STARTED;

    @Column(name = "test_completion_percent", nullable = false)
    private int testCompletionPercent;

    @Column(name = "defect_count", nullable = false)
    private int defectCount;

    @Column(name = "uat_defects", nullable = false)
    private int uatDefects;

    @Column(name = "prod_defects", nullable = false)
    private int prodDefects;

    @Column(name = "test_planned_date")
    private LocalDate testPlannedDate;

    @Column(name = "test_actual_date")
    private LocalDate testActualDate;

    @Column(name = "test_execution_hours", nullable = false)
    private double testExecutionHours;
}
