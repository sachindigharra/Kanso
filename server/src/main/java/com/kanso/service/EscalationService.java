package com.kanso.service;

import com.kanso.config.KansoProperties;
import com.kanso.domain.*;
import com.kanso.repository.DocumentRepository;
import com.kanso.repository.JiraRepository;
import com.kanso.repository.OpenPointRepository;
import com.kanso.repository.UserRepository;
import com.kanso.dto.JiraDto;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Daily checks that raise deadline, stale open point and missing document alerts. */
@Service
@RequiredArgsConstructor
public class EscalationService {

    private static final Logger log = LoggerFactory.getLogger(EscalationService.class);

    public record Result(int openPointEscalations, int deadlineAlerts, int missingDocumentAlerts) {}

    private final KansoProperties properties;
    private final JiraRepository jiras;
    private final OpenPointRepository openPoints;
    private final DocumentRepository documents;
    private final UserRepository users;
    private final NotificationService notifications;
    private final AuditService audit;

    @Scheduled(cron = "0 0 8 * * *")
    public void scheduledRun() {
        log.info("Escalation run finished: {}", run());
    }

    @Transactional
    public Result run() {
        List<User> admins = users.findByRoleAndActiveTrue(Role.ADMIN);
        return new Result(escalateOpenPoints(admins), alertDeadlines(), alertMissingDocuments(admins));
    }

    private int escalateOpenPoints(List<User> admins) {
        int days = properties.escalation().openPointDays();
        Instant cutoff = Instant.now().minus(days, ChronoUnit.DAYS);
        int count = 0;
        for (OpenPoint point : openPoints.findAllOpenWithJira()) {
            if (point.isEscalated() || !point.getCreatedAt().isBefore(cutoff)) {
                continue;
            }
            Jira jira = point.getJira();
            String message = "Open point unresolved for more than " + days + " days: " + point.getDescription();
            notifications.notify(jira.getAssignedBa(), jira.getJiraKey(), "ESCALATION", message);
            admins.forEach(a -> notifications.notify(a, jira.getJiraKey(), "ESCALATION", message));
            point.setEscalated(true);
            audit.record(jira, null, "ESCALATED", "openPoint", null, point.getDescription());
            count++;
        }
        return count;
    }

    private int alertDeadlines() {
        LocalDate today = LocalDate.now();
        LocalDate limit = today.plusDays(properties.escalation().deadlineWarningDays());
        int count = 0;
        for (Jira jira : jiras.findAll()) {
            if (jira.getPhase().isDone() || jira.getDueDate() == null || jira.getDueDate().isAfter(limit)) {
                continue;
            }
            String message = JiraDto.isOverdue(jira, today)
                    ? "is overdue (due " + jira.getDueDate() + ")"
                    : "is due on " + jira.getDueDate();
            String text = jira.getJiraKey() + " " + message;
            for (User u : new User[]{jira.getAssignedBa(), jira.getAssignedDeveloper(), jira.getAssignedTester()}) {
                notifications.notifyOnce(u, jira.getJiraKey(), "DEADLINE", text);
            }
            count++;
        }
        return count;
    }

    private int alertMissingDocuments(List<User> admins) {
        Set<Long> withFsd = new HashSet<>(documents.findJiraIdsWithFsd());
        int count = 0;
        for (Jira jira : jiras.findAll()) {
            boolean hasFsd = withFsd.contains(jira.getId()) || (jira.getFsdLink() != null && !jira.getFsdLink().isBlank());
            if (jira.getPhase().isDone() || !jira.getPhase().isAfter(Phase.DESIGN) || hasFsd) {
                continue;
            }
            String text = jira.getJiraKey() + " has no FSD document";
            notifications.notifyOnce(jira.getAssignedBa(), jira.getJiraKey(), "DOCUMENT_MISSING", text);
            admins.forEach(a -> notifications.notifyOnce(a, jira.getJiraKey(), "DOCUMENT_MISSING", text));
            count++;
        }
        return count;
    }
}
