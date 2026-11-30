package com.kanso.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.ColumnDefault;

import java.time.Instant;
import java.time.LocalDate;

/** A dated update on a Jira: what was done, progress, next steps, blockers, testing and business validation. */
@Entity
@Table(name = "worklog_entries", indexes = {
        @Index(name = "idx_worklog_jira_date", columnList = "jira_id, entry_date"),
        @Index(name = "idx_worklog_date", columnList = "entry_date")})
@Getter
@Setter
@NoArgsConstructor
public class WorklogEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "jira_id")
    private Jira jira;

    @ManyToOne(optional = false)
    @JoinColumn(name = "author_id")
    private User author;

    /** The author's role when the update was posted, so history survives later role changes. */
    @Enumerated(EnumType.STRING)
    @Column(name = "author_role", nullable = false)
    private Role authorRole;

    /** The day the update is about (usually today). */
    @Column(name = "entry_date", nullable = false)
    private LocalDate entryDate;

    @Column(name = "completed_today", length = 2000)
    private String completedToday;

    @Column(name = "progress_percent")
    private Integer progressPercent;

    @Column(name = "status_note", length = 500)
    private String statusNote;

    @Column(name = "next_steps", length = 2000)
    private String nextSteps;

    @Column(length = 2000)
    private String blockers;

    @Column(name = "testing_activities", length = 2000)
    private String testingActivities;

    @Enumerated(EnumType.STRING)
    @Column(name = "testing_status")
    private TestStatus testingStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "validation_status")
    private ValidationStatus validationStatus;

    @Column(length = 4000)
    private String comments;

    /** True for history brought in from an Excel or CSV tracker. It is left out of per-person activity statistics. */
    @Column(nullable = false)
    @ColumnDefault("false")
    private boolean imported;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at")
    private Instant updatedAt;
}
