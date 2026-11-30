package com.kanso.service;

import com.kanso.domain.*;
import com.kanso.dto.Views.*;
import com.kanso.repository.*;
import com.kanso.security.CurrentUser;
import com.kanso.web.ApiException;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Open points, blockers, documents and time entries attached to a Jira. */
@Service
@RequiredArgsConstructor
@Transactional
public class JiraItemService {

    public record Download(Resource resource, String fileName, String contentType) {}

    private final JiraRepository jiras;
    private final OpenPointRepository openPoints;
    private final BlockerRepository blockers;
    private final DocumentRepository documents;
    private final TimeEntryRepository timeEntries;
    private final AuditLogRepository auditLogs;
    private final AuditService audit;
    private final NotificationService notifications;
    private final StorageService storage;
    private final CurrentUser currentUser;
    private final JiraAccess access;

    // ---------- open points ----------

    @Transactional(readOnly = true)
    public List<ItemView> listOpenPoints(Long jiraId) {
        requireJira(jiraId);
        return openPoints.findByJiraIdOrderByCreatedAtDesc(jiraId).stream()
                .map(o -> item(o.getId(), o.getDescription(), o.getStatus(), o.getRaisedBy(), o.getCreatedAt(), o.getResolvedBy(), o.getResolvedAt()))
                .toList();
    }

    public ItemView addOpenPoint(Long jiraId, String description) {
        Jira jira = requireJira(jiraId);
        User actor = currentUser.get();
        OpenPoint point = new OpenPoint();
        point.setJira(jira);
        point.setDescription(description);
        point.setRaisedBy(actor);
        openPoints.save(point);
        audit.record(jira, actor, "OPEN_POINT_ADDED", "openPoint", null, description);
        notifications.notifyJiraTeam(jira, actor, "OPEN_POINT", jira.getJiraKey() + ": new open point - " + description, false);
        return item(point.getId(), description, point.getStatus(), actor, point.getCreatedAt(), null, null);
    }

    public void resolveOpenPoint(Long jiraId, Long pointId) {
        Jira jira = requireJira(jiraId);
        User actor = currentUser.get();
        OpenPoint point = openPoints.findById(pointId)
                .filter(p -> p.getJira().getId().equals(jiraId))
                .orElseThrow(() -> ApiException.notFound("Open point"));
        if (point.getStatus() == ItemStatus.RESOLVED) {
            return;
        }
        point.setStatus(ItemStatus.RESOLVED);
        point.setResolvedBy(actor);
        point.setResolvedAt(Instant.now());
        audit.record(jira, actor, "OPEN_POINT_RESOLVED", "openPoint", point.getDescription(), "RESOLVED");
    }

    // ---------- blockers ----------

    @Transactional(readOnly = true)
    public List<ItemView> listBlockers(Long jiraId) {
        requireJira(jiraId);
        return blockers.findByJiraIdOrderByCreatedAtDesc(jiraId).stream()
                .map(b -> item(b.getId(), b.getDescription(), b.getStatus(), b.getRaisedBy(), b.getCreatedAt(), b.getResolvedBy(), b.getResolvedAt()))
                .toList();
    }

    public ItemView addBlocker(Long jiraId, String description) {
        Jira jira = requireJira(jiraId);
        User actor = currentUser.get();
        Blocker blocker = new Blocker();
        blocker.setJira(jira);
        blocker.setDescription(description);
        blocker.setRaisedBy(actor);
        blockers.save(blocker);
        audit.record(jira, actor, "BLOCKER_ADDED", "blocker", null, description);
        notifications.notifyJiraTeam(jira, actor, "BLOCKER", jira.getJiraKey() + ": blocker added - " + description, true);
        return item(blocker.getId(), description, blocker.getStatus(), actor, blocker.getCreatedAt(), null, null);
    }

    public void resolveBlocker(Long jiraId, Long blockerId) {
        Jira jira = requireJira(jiraId);
        User actor = currentUser.get();
        Blocker blocker = blockers.findById(blockerId)
                .filter(b -> b.getJira().getId().equals(jiraId))
                .orElseThrow(() -> ApiException.notFound("Blocker"));
        if (blocker.getStatus() == ItemStatus.RESOLVED) {
            return;
        }
        blocker.setStatus(ItemStatus.RESOLVED);
        blocker.setResolvedBy(actor);
        blocker.setResolvedAt(Instant.now());
        audit.record(jira, actor, "BLOCKER_RESOLVED", "blocker", blocker.getDescription(), "RESOLVED");
    }

    // ---------- documents ----------

    @Transactional(readOnly = true)
    public List<DocumentView> listDocuments(Long jiraId) {
        requireJira(jiraId);
        return documents.findByJiraIdOrderByUploadedAtDesc(jiraId).stream().map(DocumentView::of).toList();
    }

    public DocumentView addDocument(Long jiraId, DocType type, String name, String link, MultipartFile file) {
        Jira jira = requireJira(jiraId);
        User actor = currentUser.get();
        boolean hasFile = file != null && !file.isEmpty();
        boolean hasLink = StringUtils.hasText(link);
        if (hasFile == hasLink) {
            throw ApiException.badRequest("Provide either a file or a link");
        }
        JiraDocument doc = new JiraDocument();
        doc.setJira(jira);
        doc.setDocType(type);
        doc.setUploadedBy(actor);
        if (hasFile) {
            doc.setName(StringUtils.hasText(name) ? name : file.getOriginalFilename());
            doc.setStoragePath(storage.store(file, jira.getJiraKey()));
            doc.setContentType(file.getContentType());
            doc.setSizeBytes(file.getSize());
        } else {
            if (!link.startsWith("http://") && !link.startsWith("https://")) {
                throw ApiException.badRequest("Link must start with http:// or https://");
            }
            doc.setName(StringUtils.hasText(name) ? name : link);
            doc.setExternalUrl(link);
        }
        documents.save(doc);
        audit.record(jira, actor, "DOCUMENT_ADDED", type.name(), null, doc.getName());
        return DocumentView.of(doc);
    }

    @Transactional(readOnly = true)
    public Download download(Long documentId) {
        JiraDocument doc = documents.findById(documentId).orElseThrow(() -> ApiException.notFound("Document"));
        if (doc.getStoragePath() == null) {
            throw ApiException.badRequest("This document is a link, not an uploaded file");
        }
        String contentType = doc.getContentType() == null ? "application/octet-stream" : doc.getContentType();
        return new Download(storage.load(doc.getStoragePath()), doc.getName(), contentType);
    }

    // ---------- time tracking ----------

    @Transactional(readOnly = true)
    public List<TimeEntryView> listTime(Long jiraId) {
        requireJira(jiraId);
        return timeEntries.findByJiraIdOrderByWorkDateDescIdDesc(jiraId).stream().map(TimeEntryView::of).toList();
    }

    public TimeEntryView logTime(Long jiraId, double hours, LocalDate workDate, String note) {
        Jira jira = requireJira(jiraId);
        User actor = currentUser.get();
        access.requireAssigned(jira, actor, Role.DEVELOPER);
        TimeEntry entry = new TimeEntry();
        entry.setJira(jira);
        entry.setUser(actor);
        entry.setHours(hours);
        entry.setWorkDate(workDate == null ? LocalDate.now() : workDate);
        entry.setNote(note);
        timeEntries.save(entry);
        timeEntries.flush();
        jira.setLoggedHours(timeEntries.sumHours(jiraId));
        audit.record(jira, actor, "TIME_LOGGED", "loggedHours", null, hours + "h");
        return TimeEntryView.of(entry);
    }

    // ---------- audit trail ----------

    @Transactional(readOnly = true)
    public List<AuditView> auditTrail(Long jiraId) {
        requireJira(jiraId);
        return auditLogs.findByJiraIdOrderByCreatedAtDescIdDesc(jiraId).stream().map(AuditView::of).toList();
    }

    // ---------- helpers ----------

    private Jira requireJira(Long id) {
        return jiras.findById(id).orElseThrow(() -> ApiException.notFound("Jira"));
    }

    private ItemView item(Long id, String description, ItemStatus status, User raisedBy, Instant createdAt,
                          User resolvedBy, Instant resolvedAt) {
        Instant end = resolvedAt != null ? resolvedAt : Instant.now();
        return new ItemView(id, description, status, raisedBy == null ? null : raisedBy.getName(), createdAt,
                resolvedBy == null ? null : resolvedBy.getName(), resolvedAt, Duration.between(createdAt, end).toDays());
    }
}
