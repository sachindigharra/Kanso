package com.kanso;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Runs against the seeded demo data: three updates today, four yesterday, and phase history for every Jira. */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:kanso-test-reports;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE")
@AutoConfigureMockMvc
class ReportsIntegrationTest extends ApiTestSupport {

    @Test
    void reportsRequireSignIn() throws Exception {
        getRaw(null, "/api/reports/daily").andExpect(status().isUnauthorized());
    }

    @Test
    void dailyReportSummarisesUpdatesBlockersAndOpenWork() throws Exception {
        JsonNode report = getJson(login("viewer@kanso.io"), "/api/reports/daily");
        assertEquals(LocalDate.now().toString(), report.get("date").asText());

        JsonNode summary = report.get("summary");
        assertEquals(3, summary.get("updates").asInt());
        assertEquals(3, summary.get("jiraUpdated").asInt());
        assertEquals(3, summary.get("contributors").asInt());
        assertEquals(2, summary.get("completedItems").asInt());
        assertEquals(5, summary.get("openJira").asInt());
        assertEquals(1, summary.get("blockedJira").asInt());
        assertEquals(2, summary.get("jiraWithoutUpdate").asInt());

        String completed = report.get("completed").toString();
        assertTrue(completed.contains("Unit tests complete, pull request raised") && completed.contains("Retested the defect fixes"));
        assertTrue(report.get("blockers").toString().contains("\"TRACKED\""));

        JsonNode tasks = report.get("openTasks");
        assertEquals(5, tasks.size());
        assertEquals("ORD-103", tasks.get(0).get("jiraKey").asText(), "overdue work is listed first");
        assertTrue(tasks.get(0).get("overdue").asBoolean());
    }

    @Test
    void dailyReportForAPastDayDoesNotDuplicateTrackedBlockers() throws Exception {
        JsonNode report = getJson(login("admin@kanso.io"), "/api/reports/daily?date=" + LocalDate.now().minusDays(1));
        assertEquals(4, report.get("summary").get("updates").asInt());

        int tracked = 0;
        int reported = 0;
        String reportedKey = null;
        for (JsonNode blocker : report.get("blockers")) {
            if ("TRACKED".equals(blocker.get("source").asText())) {
                tracked++;
            } else {
                reported++;
                reportedKey = blocker.get("jiraKey").asText();
            }
        }
        assertEquals(1, tracked);
        assertEquals(1, reported, "the ORD-103 text matches its tracked blocker and is not listed twice");
        assertEquals("ORD-101", reportedKey);
    }

    @Test
    void weeklyReportTracksMovementAcrossStatuses() throws Exception {
        String admin = login("admin@kanso.io");
        JsonNode before = getJson(admin, "/api/reports/weekly");
        LocalDate start = LocalDate.parse(before.get("weekStart").asText());
        assertEquals(DayOfWeek.MONDAY, start.getDayOfWeek());
        assertEquals(start.plusDays(6), LocalDate.parse(before.get("weekEnd").asText()));
        assertEquals(7, before.get("days").size());

        long updates = 0;
        for (JsonNode day : before.get("days")) {
            updates += day.get("updates").asLong();
        }
        assertEquals(before.get("summary").get("updates").asLong(), updates);

        long forward = before.get("summary").get("movedForward").asLong();
        long testing = before.get("phaseAtEnd").get("TESTING").asLong();
        long uat = before.get("phaseAtEnd").get("UAT").asLong();

        long id = jiraId(admin, "ORD-104");
        postJson(admin, "/api/jiras/" + id + "/transition", "{\"targetPhase\":\"UAT\"}").andExpect(status().isOk());

        JsonNode after = getJson(admin, "/api/reports/weekly");
        assertEquals(forward + 1, after.get("summary").get("movedForward").asLong());
        assertEquals(testing - 1, after.get("phaseAtEnd").get("TESTING").asLong());
        assertEquals(uat + 1, after.get("phaseAtEnd").get("UAT").asLong());

        boolean moved = false;
        for (JsonNode movement : after.get("movements")) {
            moved |= "ORD-104".equals(movement.get("jiraKey").asText()) && "TESTING".equals(movement.get("from").asText())
                    && "UAT".equals(movement.get("to").asText()) && "Priya Manager".equals(movement.get("by").asText());
        }
        assertTrue(moved, "the transition is listed with who made it");
        boolean inMatrix = false;
        for (JsonNode cell : after.get("movementMatrix")) {
            inMatrix |= "TESTING".equals(cell.get("from").asText()) && "UAT".equals(cell.get("to").asText());
        }
        assertTrue(inMatrix);
    }

    @Test
    void weeklyReportForAWeekBeforeAnyJiraExistedIsEmpty() throws Exception {
        JsonNode report = getJson(login("admin@kanso.io"), "/api/reports/weekly?date=" + LocalDate.now().minusMonths(4));
        assertEquals(0, report.get("summary").get("updates").asInt());
        assertEquals(0, report.get("summary").get("created").asInt());
        long total = 0;
        for (JsonNode count : report.get("phaseAtEnd")) {
            total += count.asLong();
        }
        assertEquals(0, total, "Jira that did not exist yet are not counted");
    }

    @Test
    void weeklyProgressOfAJiraFinishedByAPhaseChangeIsOneHundredPercent() throws Exception {
        String admin = login("admin@kanso.io");
        postJson(admin, "/api/jiras", "{\"jiraKey\":\"RPT-1\",\"title\":\"Finished without a worklog\",\"projectId\":1}")
                .andExpect(status().isCreated());
        long id = jiraId(admin, "RPT-1");
        putJson(admin, "/api/jiras/" + id + "/design", "{\"fsdLink\":\"https://example.test/fsd\"}").andExpect(status().isOk());
        postJson(admin, "/api/jiras/" + id + "/transition", "{\"targetPhase\":\"DEPLOYED\"}").andExpect(status().isOk());

        JsonNode row = null;
        for (JsonNode jira : getJson(admin, "/api/reports/weekly").get("jiras")) {
            if ("RPT-1".equals(jira.get("jiraKey").asText())) {
                row = jira;
            }
        }
        assertNotNull(row, "a Jira that moved this week is part of the weekly summary");
        assertEquals("DEPLOYED", row.get("phaseAtEnd").asText());
        assertEquals(100, row.get("progressEnd").asInt());
    }

    @Test
    void monthlyReportShowsClosureStatisticsTrendAndTeam() throws Exception {
        String viewer = login("viewer@kanso.io");
        YearMonth month = YearMonth.from(LocalDate.now().minusDays(2));
        JsonNode report = getJson(viewer, "/api/reports/monthly?month=" + month);

        assertEquals(month.toString(), report.get("month").asText());
        JsonNode summary = report.get("summary");
        assertTrue(summary.get("closed").asLong() >= 1, "ORD-099 was deployed two days ago");
        assertTrue(report.get("closedByType").get("FEATURE").asLong() >= 1);
        double rate = summary.get("closureRate").asDouble();
        assertTrue(rate >= 0 && rate <= 100);

        JsonNode trend = report.get("trend");
        assertEquals(6, trend.size());
        assertEquals(month.toString(), trend.get(5).get("month").asText());
        assertFalse(report.get("weeks").isEmpty());

        boolean developerListed = false;
        for (JsonNode member : report.get("team")) {
            double completion = member.get("completionRate").asDouble();
            assertTrue(completion >= 0 && completion <= 100);
            developerListed |= "Diana Coder".equals(member.get("name").asText()) && "DEVELOPER".equals(member.get("role").asText());
        }
        assertTrue(developerListed);

        getRaw(viewer, "/api/reports/monthly?month=2026-13").andExpect(status().isBadRequest());
    }
}
