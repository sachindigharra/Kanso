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
import java.time.temporal.ChronoUnit;

/** Creates demo users, a project and sample Jira on first start (empty database only). */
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

        Project project = new Project();
        project.setName("Order Platform");
        project.setDescription("Customer ordering and fulfilment platform");
        projects.save(project);

        String month = YearMonth.now().toString();
        LocalDate today = LocalDate.now();

        Jira design = jira("ORD-101", "Customer address validation", JiraType.FEATURE, Priority.HIGH, Phase.DESIGN,
                project, month, ba, dev, tester, 5, today.plusDays(14));
        design.setDesignStatus(WorkStatus.IN_PROGRESS);
        design.setDesignPlannedDate(today.plusDays(3));

        Jira dev1 = jira("ORD-102", "Bulk order import", JiraType.ENHANCEMENT, Priority.MEDIUM, Phase.DEVELOPMENT,
                project, month, ba2, dev2, tester, 8, today.plusDays(10));
        dev1.setFsdLink("https://example.com/fsd/ord-102");
        dev1.setDesignStatus(WorkStatus.COMPLETED);
        dev1.setDesignActualDate(today.minusDays(6));
        dev1.setDevStatus(WorkStatus.IN_PROGRESS);
        dev1.setCodeReviewStatus(CodeReviewStatus.IN_REVIEW);
        dev1.setLoggedHours(12);

        Jira blocked = jira("ORD-103", "Payment gateway retry", JiraType.BUG_FIX, Priority.CRITICAL, Phase.DEVELOPMENT,
                project, month, ba, dev, tester, 3, today.minusDays(2));
        blocked.setFsdLink("https://example.com/fsd/ord-103");
        blocked.setDesignStatus(WorkStatus.COMPLETED);
        blocked.setDesignActualDate(today.minusDays(9));
        blocked.setDevStatus(WorkStatus.IN_PROGRESS);
        blocked.setCodeReviewStatus(CodeReviewStatus.REJECTED);
        blocked.setCodeReviewRejections(1);

        Jira testing = jira("ORD-104", "Invoice PDF export", JiraType.FEATURE, Priority.MEDIUM, Phase.TESTING,
                project, month, ba2, dev2, tester, 5, today.plusDays(5));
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
                project, month, ba, dev, tester, 2, today.plusDays(2));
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

        Jira deployed = jira("ORD-099", "Order status webhook", JiraType.FEATURE, Priority.LOW, Phase.DEPLOYED,
                project, month, ba2, dev, tester, 5, today.minusDays(3));
        deployed.setFsdLink("https://example.com/fsd/ord-099");
        deployed.setDesignStatus(WorkStatus.COMPLETED);
        deployed.setDesignActualDate(today.minusDays(20));
        deployed.setDevStatus(WorkStatus.COMPLETED);
        deployed.setDevActualDate(today.minusDays(10));
        deployed.setCodeReviewStatus(CodeReviewStatus.APPROVED);
        deployed.setTestCaseStatus(TestStatus.PASSED);
        deployed.setTestCompletionPercent(100);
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
                      String month, User ba, User dev, User tester, int points, LocalDate due) {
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
        j.setClientName("Acme Retail");
        j.setSprint("Sprint 24");
        j.setCreatedAt(Instant.now().minus(25, ChronoUnit.DAYS));
        return j;
    }
}
