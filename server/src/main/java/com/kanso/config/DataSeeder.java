package com.kanso.config;

import com.kanso.domain.*;
import com.kanso.repository.*;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;

/** Creates demo users, a project, sample Jira, worklog updates and history on first start (empty database only). */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "kanso.seed", name = "enabled", havingValue = "true")
public class DataSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);
    public static final String DEMO_PASSWORD = "Kanso@123";

    private final UserRepository users;
    private final ProjectRepository projects;
    private final JiraRepository jiras;
    private final OpenPointRepository openPoints;
    private final BlockerRepository blockers;
    private final WorklogRepository worklogs;
    private final AuditLogRepository auditLogs;
    private final PasswordEncoder passwordEncoder;

    @Override
    @Transactional
    public void run(String... args) {
        if (users.count() > 0) {
            return;
        }
        User admin = user("Priya Manager", "admin@kanso.io", Role.ADMIN);
        User ba = user("Bruno Analyst", "ba@kanso.io", Role.BUSINESS_ANALYST);
        User ba2 = user("Beatrice Analyst", "ba2@kanso.io", Role.BUSINESS_ANALYST);
        User dev = user("Dev Kumar", "dev@kanso.io", Role.DEVELOPER);
        User dev2 = user("Diana Coder", "dev2@kanso.io", Role.DEVELOPER);
        User tester = user("Tara Tester", "tester@kanso.io", Role.TESTER);
        user("Victor Viewer", "viewer@kanso.io", Role.VIEWER);
        User pending = user("Nina Newhire", "nina@kanso.io", Role.VIEWER);
        pending.setApproved(false);
        users.save(pending);

        Project project = new Project();
        project.setName("Order Platform");
        project.setDescription("Customer ordering and fulfilment platform");
        projects.save(project);

        String month = YearMonth.now().toString();
        LocalDate today = LocalDate.now();

        Jira design = jira("ORD-101", "Customer address validation", JiraType.FEATURE, Priority.HIGH, Phase.DESIGN,
                project, month, ba, dev, tester, 5, today.plusDays(14), 25);
        design.setDesignStatus(WorkStatus.IN_PROGRESS);
        design.setDesignPlannedDate(today.plusDays(3));

        Jira dev1 = jira("ORD-102", "Bulk order import", JiraType.ENHANCEMENT, Priority.MEDIUM, Phase.DEVELOPMENT,
                project, month, ba2, dev2, tester, 8, today.plusDays(10), 55);
        dev1.setFsdLink("https://example.com/fsd/ord-102");
        dev1.setDesignStatus(WorkStatus.COMPLETED);
        dev1.setDesignActualDate(today.minusDays(6));
        dev1.setDevStatus(WorkStatus.IN_PROGRESS);
        dev1.setCodeReviewStatus(CodeReviewStatus.IN_REVIEW);
        dev1.setLoggedHours(12);

        Jira blocked = jira("ORD-103", "Payment gateway retry", JiraType.BUG_FIX, Priority.CRITICAL, Phase.DEVELOPMENT,
                project, month, ba, dev, tester, 3, today.minusDays(2), 35);
        blocked.setFsdLink("https://example.com/fsd/ord-103");
        blocked.setDesignStatus(WorkStatus.COMPLETED);
        blocked.setDesignActualDate(today.minusDays(9));
        blocked.setDevStatus(WorkStatus.IN_PROGRESS);
        blocked.setCodeReviewStatus(CodeReviewStatus.REJECTED);
        blocked.setCodeReviewRejections(1);

        Jira testing = jira("ORD-104", "Invoice PDF export", JiraType.FEATURE, Priority.MEDIUM, Phase.TESTING,
                project, month, ba2, dev2, tester, 5, today.plusDays(5), 80);
        testing.setFsdLink("https://example.com/fsd/ord-104");
        testing.setDesignStatus(WorkStatus.COMPLETED);
        testing.setDesignActualDate(today.minusDays(15));
        testing.setDevStatus(WorkStatus.COMPLETED);
        testing.setDevActualDate(today.minusDays(4));
        testing.setCodeReviewStatus(CodeReviewStatus.APPROVED);
        testing.setTestCaseStatus(TestStatus.IN_PROGRESS);
        testing.setTestCompletionPercent(60);
        testing.setDefectCount(2);
        testing.setTestExecutionHours(6);
        testing.setLoggedHours(20);

        Jira uat = jira("ORD-105", "Prod: duplicate shipment mails", JiraType.PRODUCTION_ISSUE, Priority.HIGH, Phase.UAT,
                project, month, ba, dev, tester, 2, today.plusDays(2), 90);
        uat.setFsdLink("https://example.com/fsd/ord-105");
        uat.setDesignStatus(WorkStatus.COMPLETED);
        uat.setDesignActualDate(today.minusDays(12));
        uat.setDevStatus(WorkStatus.COMPLETED);
        uat.setDevActualDate(today.minusDays(7));
        uat.setCodeReviewStatus(CodeReviewStatus.APPROVED);
        uat.setTestCaseStatus(TestStatus.PASSED);
        uat.setTestCompletionPercent(100);
        uat.setUatDefects(1);
        uat.setTestExecutionHours(4);
        uat.setBusinessValidationStatus(ValidationStatus.IN_PROGRESS);

        Jira deployed = jira("ORD-099", "Order status webhook", JiraType.FEATURE, Priority.LOW, Phase.DEPLOYED,
                project, month, ba2, dev, tester, 5, today.minusDays(3), 100);
        deployed.setFsdLink("https://example.com/fsd/ord-099");
        deployed.setDesignStatus(WorkStatus.COMPLETED);
        deployed.setDesignActualDate(today.minusDays(20));
        deployed.setDevStatus(WorkStatus.COMPLETED);
        deployed.setDevActualDate(today.minusDays(10));
        deployed.setCodeReviewStatus(CodeReviewStatus.APPROVED);
        deployed.setTestCaseStatus(TestStatus.PASSED);
        deployed.setTestCompletionPercent(100);
        deployed.setBusinessValidationStatus(ValidationStatus.VALIDATED);
        deployed.setCompletedAt(Instant.now().minus(2, ChronoUnit.DAYS));

        jiras.saveAll(java.util.List.of(design, dev1, blocked, testing, uat, deployed));

        OpenPoint point = new OpenPoint();
        point.setJira(design);
        point.setDescription("Confirm which countries require postcode validation");
        point.setRaisedBy(ba);
        point.setCreatedAt(Instant.now().minus(7, ChronoUnit.DAYS));
        openPoints.save(point);

        Blocker blocker = new Blocker();
        blocker.setJira(blocked);
        blocker.setDescription("Waiting for sandbox credentials from the payment provider");
        blocker.setRaisedBy(dev);
        blockers.save(blocker);

        // ---- history: creation and phase transitions, back-dated so reports and timelines have content ----
        for (Jira j : java.util.List.of(design, dev1, blocked, testing, uat, deployed)) {
            event(j, admin, "CREATED", null, null, j.getTitle(), 25);
        }
        move(dev1, ba2, Phase.DESIGN, Phase.DEVELOPMENT, 6);
        move(blocked, ba, Phase.DESIGN, Phase.DEVELOPMENT, 9);
        move(testing, ba2, Phase.DESIGN, Phase.DEVELOPMENT, 15);
        move(testing, dev2, Phase.DEVELOPMENT, Phase.TESTING, 4);
        move(uat, ba, Phase.DESIGN, Phase.DEVELOPMENT, 12);
        move(uat, dev, Phase.DEVELOPMENT, Phase.TESTING, 8);
        move(uat, tester, Phase.TESTING, Phase.UAT, 3);
        move(deployed, ba2, Phase.DESIGN, Phase.DEVELOPMENT, 20);
        move(deployed, dev, Phase.DEVELOPMENT, Phase.TESTING, 14);
        move(deployed, tester, Phase.TESTING, Phase.UAT, 10);
        move(deployed, ba2, Phase.UAT, Phase.READY_FOR_DEPLOYMENT, 6);
        move(deployed, admin, Phase.READY_FOR_DEPLOYMENT, Phase.DEPLOYED, 2);

        // ---- worklog updates ----
        update(design, ba, 3, "Gathered requirements from the client call", 10, null, "Draft the FSD", null, null, null, null, null);
        update(design, ba, 1, "FSD draft shared for review", 25, "Waiting for client answers", "Get answers on postcode rules",
                "Open question on postcode validation per country", null, null, null, null);

        update(dev1, dev2, 5, "Created the import endpoint skeleton and validation rules", 20, null, "Implement the CSV parser", null, null, null, null, null);
        update(dev1, dev2, 4, "CSV parser done, started the mapping layer", 35, null, "Finish mapping and add unit tests", null, null, null, null, null);
        update(dev1, dev2, 2, "Mapping layer complete, unit tests for 3 of 7 rules", 50, null, "Finish unit tests and raise the PR", null, null, null, null, null);
        update(dev1, dev2, 0, "Unit tests complete, pull request raised", 55, "Waiting for code review", "Address review comments", null, null, null, null, null);

        update(blocked, dev, 3, "Reproduced the retry storm in the sandbox", 20, null, "Fix retry back-off", null, null, null, null, null);
        update(blocked, dev, 1, "Back-off fix prepared", 35, null, "Verify against the provider sandbox",
                "Waiting for sandbox credentials from the payment provider", null, null, null, null);
        update(blocked, dev, 0, null, null, null, null, null, null, null, null, "Chased the provider again - they promised credentials tomorrow");

        update(testing, dev2, 6, "PDF template implemented", 60, null, "Raise the PR", null, null, null, null, null);
        update(testing, dev2, 4, "Code review fixes applied, moved to testing", 75, null, "Support testing", null, null, null, null, null);
        update(testing, tester, 3, null, 78, null, "Execute the scenarios", null, "Prepared 20 test scenarios", TestStatus.IN_PROGRESS, null, null);
        update(testing, tester, 1, null, 80, null, "Continue execution", null, "Executed 12 of 20 scenarios, 2 defects logged", null, null, null);
        update(testing, tester, 0, "Retested the defect fixes", null, null, "Finish the remaining 4 scenarios and sign off", null,
                "Executed 16 of 20 scenarios", TestStatus.IN_PROGRESS, null, null);

        update(uat, tester, 3, "System testing complete with no open defects", 85, null, "Hand over to business validation", null,
                "Regression suite passed", TestStatus.PASSED, null, null);
        update(uat, ba, 2, "Walked the business team through the fix", 90, null, "Collect business sign-off", null, null, null,
                ValidationStatus.IN_PROGRESS, null);
        update(uat, ba, 1, null, null, null, null, null, null, null, null, "Business asked for the e-mail wording to be double-checked");

        update(deployed, ba2, 5, "Business validation complete", null, null, null, null, null, null, ValidationStatus.VALIDATED,
                "Business signed off the release");

        log.info("Seeded demo data. Sign in with admin@kanso.io / {}", DEMO_PASSWORD);
    }

    private User user(String name, String email, Role role) {
        User user = new User();
        user.setName(name);
        user.setEmail(email);
        user.setRole(role);
        user.setPasswordHash(passwordEncoder.encode(DEMO_PASSWORD));
        return users.save(user);
    }

    private Jira jira(String key, String title, JiraType type, Priority priority, Phase phase, Project project,
                      String month, User ba, User dev, User tester, int points, LocalDate due, int progress) {
        Jira j = new Jira();
        j.setJiraKey(key);
        j.setTitle(title);
        j.setType(type);
        j.setPriority(priority);
        j.setPhase(phase);
        j.setProject(project);
        j.setMonth(month);
        j.setCreatedMonth(month);
        j.setAssignedBa(ba);
        j.setAssignedDeveloper(dev);
        j.setAssignedTester(tester);
        j.setStoryPoints(points);
        j.setDueDate(due);
        j.setProgressPercent(progress);
        j.setClientName("Acme Retail");
        j.setSprint("Sprint 24");
        j.setCreatedAt(Instant.now().minus(25, ChronoUnit.DAYS));
        return j;
    }

    private void move(Jira j, User by, Phase from, Phase to, int daysAgo) {
        event(j, by, "PHASE_CHANGED", "phase", from.name(), to.name(), daysAgo);
    }

    private void event(Jira j, User by, String action, String field, String oldValue, String newValue, int daysAgo) {
        AuditLog entry = new AuditLog();
        entry.setJiraId(j.getId());
        entry.setJiraKey(j.getJiraKey());
        entry.setAction(action);
        entry.setField(field);
        entry.setOldValue(oldValue);
        entry.setNewValue(newValue);
        entry.setUserId(by.getId());
        entry.setUserName(by.getName());
        entry.setCreatedAt(Instant.now().minus(daysAgo, ChronoUnit.DAYS).minus(3, ChronoUnit.HOURS));
        auditLogs.save(entry);
    }

    private void update(Jira j, User by, int daysAgo, String completed, Integer progress, String statusNote, String next,
                        String blockerText, String testingActivities, TestStatus testingStatus,
                        ValidationStatus validation, String comments) {
        LocalDate date = LocalDate.now().minusDays(daysAgo);
        WorklogEntry w = new WorklogEntry();
        w.setJira(j);
        w.setAuthor(by);
        w.setAuthorRole(by.getRole());
        w.setEntryDate(date);
        w.setCompletedToday(completed);
        w.setProgressPercent(progress);
        w.setStatusNote(statusNote);
        w.setNextSteps(next);
        w.setBlockers(blockerText);
        w.setTestingActivities(testingActivities);
        w.setTestingStatus(testingStatus);
        w.setValidationStatus(validation);
        w.setComments(comments);
        Instant created = date.atTime(17, 30).atZone(ZoneId.systemDefault()).toInstant();
        w.setCreatedAt(created.isAfter(Instant.now()) ? Instant.now() : created);
        worklogs.save(w);
    }
}
