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

    public record UserView(Long id, String name, String email, Role role, boolean active) {
        public static UserView of(User user) {
            return new UserView(user.getId(), user.getName(), user.getEmail(), user.getRole(), user.isActive());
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
}
