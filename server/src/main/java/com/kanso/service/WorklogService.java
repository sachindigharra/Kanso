package com.kanso.service;

import com.kanso.domain.*;
import com.kanso.dto.Requests.WorklogEdit;
import com.kanso.dto.Requests.WorklogInput;
import com.kanso.dto.Views.TimelineItem;
import com.kanso.dto.Views.WorklogView;
import com.kanso.repository.AuditLogRepository;
import com.kanso.repository.JiraRepository;
import com.kanso.repository.WorklogRepository;
import com.kanso.security.CurrentUser;
import com.kanso.web.ApiException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

/** Daily updates (worklog) on a Jira and the merged timeline built from them and the audit trail. */
@Service
@RequiredArgsConstructor
@Transactional
public class WorklogService {

    /** Non-admins may back-date an update by at most this many days. */
    public static final int MAX_BACKDATE_DAYS = 14;

    private final JiraRepository jiras;
    private final WorklogRepository worklogs;
    private final AuditLogRepository auditLogs;
    private final AuditService audit;
    private final NotificationService notifications;
    private final JiraItemService items;
    private final CurrentUser currentUser;

    // ---------- queries ----------

    @Transactional(readOnly = true)
    public List<WorklogView> list(Long jiraId) {
        findJira(jiraId);
        return worklogs.findByJira(jiraId).stream().map(WorklogView::of).toList();
    }

    @Transactional(readOnly = true)
    public List<WorklogView> recent(int limit) {
        int size = Math.min(Math.max(limit, 1), 50);
        return worklogs.findRecent(PageRequest.of(0, size)).stream().map(WorklogView::of).toList();
    }

    /** Date-wise history of a Jira: daily updates, status transitions and key events, newest first. */
    @Transactional(readOnly = true)
    public List<TimelineItem> timeline(Long jiraId) {
        findJira(jiraId);
        List<TimelineItem> result = new ArrayList<>();
        for (WorklogEntry w : worklogs.findByJira(jiraId)) {
            result.add(new TimelineItem("UPDATE", w.getEntryDate(), w.getCreatedAt(), w.getAuthor().getName(),
                    w.getAuthorRole(), WorklogView.of(w), null, null, null, null));
        }
        for (AuditLog a : auditLogs.findByJiraIdOrderByCreatedAtDescIdDesc(jiraId)) {
            TimelineItem item = fromAudit(a);
            if (item != null) {
                result.add(item);
            }
        }
        result.sort(Comparator.comparing(TimelineItem::date, Comparator.reverseOrder())
                .thenComparing(TimelineItem::at, Comparator.reverseOrder()));
        return result;
    }

    // ---------- commands ----------

    public WorklogView add(Long jiraId, WorklogInput req) {
        Jira jira = findJira(jiraId);
        User actor = currentUser.get();
        if (actor.getRole() == Role.VIEWER) {
            throw ApiException.forbidden("Viewers cannot post updates");
        }
        String completed = text(req.completedToday());
        String statusNote = text(req.statusNote());
        String nextSteps = text(req.nextSteps());
        String blockers = text(req.blockers());
        String testingActivities = text(req.testingActivities());
        String comments = text(req.comments());

        boolean hasContent = Stream.of(completed, statusNote, nextSteps, blockers, testingActivities, comments)
                .anyMatch(Objects::nonNull)
                || req.progressPercent() != null || req.testingStatus() != null || req.validationStatus() != null;
        if (!hasContent) {
            throw ApiException.badRequest("Fill in at least one field before saving the update");
        }
        requireFieldPermissions(actor, testingActivities != null || req.testingStatus() != null,
                req.validationStatus() != null);

        LocalDate today = LocalDate.now();
        LocalDate date = req.entryDate() != null ? req.entryDate() : today;
        if (date.isAfter(today.plusDays(1))) {
            throw ApiException.badRequest("Updates cannot be dated in the future");
        }
        if (actor.getRole() != Role.ADMIN && date.isBefore(today.minusDays(MAX_BACKDATE_DAYS))) {
            throw ApiException.badRequest("Updates can be back-dated by at most " + MAX_BACKDATE_DAYS + " days");
        }

        // A back-dated update is kept in the history but must not overwrite newer progress on the Jira.
        LocalDate latestDate = worklogs.findLatestEntryDate(jiraId);
        boolean newest = latestDate == null || !date.isBefore(latestDate);

        WorklogEntry w = new WorklogEntry();
        w.setJira(jira);
        w.setAuthor(actor);
        w.setAuthorRole(actor.getRole());
        w.setEntryDate(date);
        w.setCompletedToday(completed);
        w.setProgressPercent(req.progressPercent());
        w.setStatusNote(statusNote);
        w.setNextSteps(nextSteps);
        w.setBlockers(blockers);
        w.setTestingActivities(testingActivities);
        w.setTestingStatus(req.testingStatus());
        w.setValidationStatus(req.validationStatus());
        w.setComments(comments);
        worklogs.save(w);

        if (newest) {
            syncCurrentState(jira, actor, w);
        }
        audit.record(jira, actor, "UPDATE_POSTED", "worklog", null, summary(w));

        if (blockers != null) {
            if (Boolean.TRUE.equals(req.raiseBlocker())) {
                items.addBlocker(jiraId, blockers);
            } else {
                notifications.notifyJiraTeam(jira, actor, "BLOCKER",
                        jira.getJiraKey() + ": blocker reported - " + shorten(blockers), true);
            }
        } else if (comments != null) {
            notifications.notifyJiraTeam(jira, actor, "COMMENT",
                    actor.getName() + " commented on " + jira.getJiraKey() + ": " + shorten(comments), false);
        }
        return WorklogView.of(w);
    }

    /** Corrects the text of an update. Progress and status values are changed by posting a new update. */
    public WorklogView edit(Long id, WorklogEdit req) {
        WorklogEntry w = findEntry(id);
        User actor = currentUser.get();
        if (actor.getRole() != Role.ADMIN && !w.getAuthor().getId().equals(actor.getId())) {
            throw ApiException.forbidden("You can only edit your own updates");
        }
        if (req.testingActivities() != null) {
            requireFieldPermissions(actor, true, false);
        }
        String before = summary(w);
        if (req.completedToday() != null) w.setCompletedToday(text(req.completedToday()));
        if (req.statusNote() != null) w.setStatusNote(text(req.statusNote()));
        if (req.nextSteps() != null) w.setNextSteps(text(req.nextSteps()));
        if (req.blockers() != null) w.setBlockers(text(req.blockers()));
        if (req.testingActivities() != null) w.setTestingActivities(text(req.testingActivities()));
        if (req.comments() != null) w.setComments(text(req.comments()));
        if (isEmpty(w)) {
            throw ApiException.badRequest("An update cannot be empty");
        }
        w.setUpdatedAt(Instant.now());
        audit.record(w.getJira(), actor, "UPDATE_EDITED", "worklog", before, summary(w));
        return WorklogView.of(w);
    }

    public void delete(Long id) {
        WorklogEntry w = findEntry(id);
        audit.record(w.getJira(), currentUser.get(), "UPDATE_DELETED", "worklog", summary(w), null);
        worklogs.delete(w);
    }

    // ---------- helpers ----------

    private void syncCurrentState(Jira jira, User actor, WorklogEntry w) {
        if (w.getProgressPercent() != null) {
            audit.change(jira, actor, "UPDATED", "progressPercent", jira.getProgressPercent(), w.getProgressPercent(),
                    jira::setProgressPercent);
        }
        if (w.getValidationStatus() != null) {
            audit.change(jira, actor, "UPDATED", "businessValidationStatus", jira.getBusinessValidationStatus(),
                    w.getValidationStatus(), jira::setBusinessValidationStatus);
        }
        if (w.getTestingStatus() != null) {
            audit.change(jira, actor, "UPDATED", "testCaseStatus", jira.getTestCaseStatus(), w.getTestingStatus(),
                    jira::setTestCaseStatus);
        }
    }

    private static void requireFieldPermissions(User actor, boolean testingFields, boolean validationField) {
        Role role = actor.getRole();
        if (testingFields && role != Role.TESTER && role != Role.ADMIN) {
            throw ApiException.forbidden("Only testers can record testing activities and testing status");
        }
        if (validationField && role != Role.BUSINESS_ANALYST && role != Role.TESTER && role != Role.ADMIN) {
            throw ApiException.forbidden("Only business analysts and testers can record business validation");
        }
    }

    private static boolean isEmpty(WorklogEntry w) {
        return Stream.of(w.getCompletedToday(), w.getStatusNote(), w.getNextSteps(), w.getBlockers(),
                w.getTestingActivities(), w.getComments()).allMatch(Objects::isNull)
                && w.getProgressPercent() == null && w.getTestingStatus() == null && w.getValidationStatus() == null;
    }

    private static String summary(WorklogEntry w) {
        return Stream.of(w.getCompletedToday(), w.getStatusNote(), w.getNextSteps(), w.getBlockers(),
                        w.getTestingActivities(), w.getComments())
                .filter(Objects::nonNull).findFirst().map(WorklogService::shorten)
                .orElse(w.getProgressPercent() != null ? "Progress " + w.getProgressPercent() + "%" : "Status update");
    }

    private static String shorten(String text) {
        return text.length() <= 200 ? text : text.substring(0, 200) + "…";
    }

    private static String text(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private Jira findJira(Long id) {
        return jiras.findById(id).orElseThrow(() -> ApiException.notFound("Jira"));
    }

    private WorklogEntry findEntry(Long id) {
        return worklogs.findById(id).orElseThrow(() -> ApiException.notFound("Update"));
    }

    private static TimelineItem fromAudit(AuditLog a) {
        LocalDate date = a.getCreatedAt().atZone(ZoneId.systemDefault()).toLocalDate();
        if ("PHASE_CHANGED".equals(a.getAction())) {
            return new TimelineItem("STATUS_CHANGE", date, a.getCreatedAt(), a.getUserName(), null, null,
                    a.getOldValue(), a.getNewValue(), a.getAction(), null);
        }
        String text = switch (a.getAction()) {
            case "CREATED" -> "source".equals(a.getField())
                    ? "Jira created (" + a.getNewValue() + ")"
                    : "Jira created" + (a.getNewValue() == null ? "" : ": " + a.getNewValue());
            case "ASSIGNED" -> assignmentText(a);
            case "BLOCKER_ADDED" -> "Blocker raised: " + a.getNewValue();
            case "BLOCKER_RESOLVED" -> "Blocker resolved: " + a.getOldValue();
            case "OPEN_POINT_ADDED" -> "Open point raised: " + a.getNewValue();
            case "OPEN_POINT_RESOLVED" -> "Open point resolved: " + a.getOldValue();
            case "DOCUMENT_ADDED" -> "Document added (" + (a.getField() == null ? "" : a.getField().replace('_', ' ').toLowerCase())
                    + "): " + a.getNewValue();
            case "CARRIED_FORWARD" -> "Carried forward from " + a.getOldValue() + " to " + a.getNewValue();
            case "ESCALATED" -> "Open point escalated: " + a.getNewValue();
            default -> null;
        };
        if (text == null) {
            return null;
        }
        return new TimelineItem("EVENT", date, a.getCreatedAt(), a.getUserName(), null, null, null, null,
                a.getAction(), text);
    }

    private static String assignmentText(AuditLog a) {
        String role = switch (a.getField() == null ? "" : a.getField()) {
            case "assignedBa" -> "Business analyst";
            case "assignedDeveloper" -> "Developer";
            case "assignedTester" -> "Tester";
            default -> "Assignee";
        };
        if (a.getNewValue() == null || "null".equals(a.getNewValue())) {
            return role + " unassigned" + (a.getOldValue() == null ? "" : " (was " + a.getOldValue() + ")");
        }
        if (a.getOldValue() == null || "null".equals(a.getOldValue())) {
            return role + " assigned: " + a.getNewValue();
        }
        return role + " changed from " + a.getOldValue() + " to " + a.getNewValue();
    }
}
