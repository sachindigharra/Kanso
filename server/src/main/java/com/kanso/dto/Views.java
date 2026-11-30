package com.kanso.dto;

import com.kanso.domain.*;

import java.time.Instant;
import java.time.LocalDate;

/** Small outbound views. */
public final class Views {

    private Views() {}

    public record UserRef(Long id, String name) {
        public static UserRef of(User user) {
            return user == null ? null : new UserRef(user.getId(), user.getName());
        }
    }

    public record ProjectRef(Long id, String name) {
        public static ProjectRef of(Project project) {
            return project == null ? null : new ProjectRef(project.getId(), project.getName());
        }
    }

    public record UserView(Long id, String name, String email, Role role, UserStatus status, Instant createdAt) {
        public static UserView of(User user) {
            return new UserView(user.getId(), user.getName(), user.getEmail(), user.getRole(), user.status(), user.getCreatedAt());
        }
    }

    public record ProjectView(Long id, String name, String description) {
        public static ProjectView of(Project project) {
            return new ProjectView(project.getId(), project.getName(), project.getDescription());
        }
    }

    public record LoginResponse(String token, UserView user) {}

    public record ItemView(
            Long id,
            String description,
            ItemStatus status,
            String raisedBy,
            Instant createdAt,
            String resolvedBy,
            Instant resolvedAt,
            long ageDays) {}

    public record DocumentView(
            Long id,
            DocType docType,
            String name,
            String externalUrl,
            boolean uploadedFile,
            Long sizeBytes,
            String uploadedBy,
            Instant uploadedAt) {
        public static DocumentView of(JiraDocument d) {
            return new DocumentView(d.getId(), d.getDocType(), d.getName(), d.getExternalUrl(),
                    d.getStoragePath() != null, d.getSizeBytes(),
                    d.getUploadedBy() == null ? null : d.getUploadedBy().getName(), d.getUploadedAt());
        }
    }

    public record AuditView(
            Long id,
            Long jiraId,
            String jiraKey,
            String action,
            String field,
            String oldValue,
            String newValue,
            String userName,
            Instant createdAt) {
        public static AuditView of(AuditLog a) {
            return new AuditView(a.getId(), a.getJiraId(), a.getJiraKey(), a.getAction(), a.getField(),
                    a.getOldValue(), a.getNewValue(), a.getUserName(), a.getCreatedAt());
        }
    }

    public record NotificationView(Long id, String jiraKey, String type, String message, boolean read, Instant createdAt) {
        public static NotificationView of(Notification n) {
            return new NotificationView(n.getId(), n.getJiraKey(), n.getType(), n.getMessage(), n.isRead(), n.getCreatedAt());
        }
    }

    public record TimeEntryView(Long id, String userName, double hours, LocalDate workDate, String note) {
        public static TimeEntryView of(TimeEntry t) {
            return new TimeEntryView(t.getId(), t.getUser().getName(), t.getHours(), t.getWorkDate(), t.getNote());
        }
    }

    public record CarryForwardResult(String fromMonth, String toMonth, int carriedForward) {}

    public record UnreadCount(long count) {}

    public record RegistrationResult(UserStatus status, String message) {}

    public record AuthOptions(boolean registrationEnabled) {}

    public record UserCounts(long pending, long active, long inactive) {}

    /** The most recent daily update on a Jira, shortened for list views. */
    public record LatestUpdate(Long id, LocalDate date, String author, Role role, String completed, String statusNote,
                               String nextSteps, String blockers, String comments, Integer progressPercent) {
        public static LatestUpdate of(WorklogEntry w) {
            if (w == null) {
                return null;
            }
            return new LatestUpdate(w.getId(), w.getEntryDate(), w.isImported() ? "Imported" : w.getAuthor().getName(), w.getAuthorRole(),
                    shorten(w.getCompletedToday()), shorten(w.getStatusNote()), shorten(w.getNextSteps()),
                    shorten(w.getBlockers()), shorten(w.getComments()), w.getProgressPercent());
        }

        private static String shorten(String text) {
            return text == null || text.length() <= 300 ? text : text.substring(0, 300) + "…";
        }
    }

    public record WorklogView(Long id, Long jiraId, String jiraKey, String jiraTitle, LocalDate entryDate,
                              Long authorId, String author, Role authorRole, String completedToday,
                              Integer progressPercent, String statusNote, String nextSteps, String blockers,
                              String testingActivities, TestStatus testingStatus, ValidationStatus validationStatus,
                              String comments, Instant createdAt, boolean edited, boolean imported) {
        public static WorklogView of(WorklogEntry w) {
            Jira j = w.getJira();
            return new WorklogView(w.getId(), j.getId(), j.getJiraKey(), j.getTitle(), w.getEntryDate(),
                    w.getAuthor().getId(), w.getAuthor().getName(), w.getAuthorRole(), w.getCompletedToday(),
                    w.getProgressPercent(), w.getStatusNote(), w.getNextSteps(), w.getBlockers(),
                    w.getTestingActivities(), w.getTestingStatus(), w.getValidationStatus(), w.getComments(),
                    w.getCreatedAt(), w.getUpdatedAt() != null, w.isImported());
        }
    }

    /**
     * One entry of a Jira timeline. kind is UPDATE (a worklog entry), STATUS_CHANGE (phase transition,
     * fromValue/toValue) or EVENT (assignment, blocker, document, carry-forward...; text).
     */
    public record TimelineItem(String kind, LocalDate date, Instant at, String user, Role role, WorklogView update,
                               String fromValue, String toValue, String action, String text) {}
}
