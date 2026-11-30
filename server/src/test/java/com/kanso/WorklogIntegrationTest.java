package com.kanso;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;

import java.time.LocalDate;
import java.util.Map;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:kanso-test-worklog;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE")
@AutoConfigureMockMvc
class WorklogIntegrationTest extends ApiTestSupport {

    private static String worklogs(long jiraId) {
        return "/api/jiras/" + jiraId + "/worklogs";
    }

    private long post(String token, long jiraId, Map<String, ?> update) throws Exception {
        String response = postJson(token, worklogs(jiraId), body(update)).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(response).get("id").asLong();
    }

    @Test
    void developerUpdateSyncsProgressAndAppearsInTimeline() throws Exception {
        String dev2 = login("dev2@kanso.io");
        long id = jiraId(dev2, "ORD-102");
        postJson(dev2, worklogs(id), body(Map.of("completedToday", "Addressed review comments", "progressPercent", 65,
                "nextSteps", "Merge the PR")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.author").value("Diana Coder"))
                .andExpect(jsonPath("$.authorRole").value("DEVELOPER"))
                .andExpect(jsonPath("$.entryDate").value(LocalDate.now().toString()));

        JsonNode jira = getJson(dev2, "/api/jiras/" + id);
        assertEquals(65, jira.get("progressPercent").asInt());
        assertEquals("Addressed review comments", jira.get("latestUpdate").get("completed").asText());

        JsonNode timeline = getJson(dev2, "/api/jiras/" + id + "/timeline");
        assertEquals("UPDATE", timeline.get(0).get("kind").asText(), "newest update comes first");
        boolean sawTransition = false;
        String previousDate = null;
        for (JsonNode item : timeline) {
            String date = item.get("date").asText();
            assertTrue(previousDate == null || date.compareTo(previousDate) <= 0, "timeline is ordered newest first");
            previousDate = date;
            sawTransition |= "STATUS_CHANGE".equals(item.get("kind").asText()) && "DEVELOPMENT".equals(item.get("toValue").asText());
        }
        assertTrue(sawTransition, "status transitions are part of the timeline");
    }

    @Test
    void emptyOrInvalidUpdatesAreRejected() throws Exception {
        String dev = login("dev@kanso.io");
        long id = jiraId(dev, "ORD-103");
        postJson(dev, worklogs(id), "{}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("at least one")));
        postJson(dev, worklogs(id), "{\"progressPercent\":120}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.progressPercent").exists());
        postJson(dev, worklogs(id), body(Map.of("completedToday", "future", "entryDate", LocalDate.now().plusDays(5).toString())))
                .andExpect(status().isBadRequest());
        String old = LocalDate.now().minusDays(30).toString();
        postJson(dev, worklogs(id), body(Map.of("completedToday", "too old", "entryDate", old))).andExpect(status().isBadRequest());

        // admins may back-fill history
        post(login("admin@kanso.io"), id, Map.of("completedToday", "backfill", "entryDate", old));
    }

    @Test
    void testingAndValidationFieldsFollowRoles() throws Exception {
        String dev = login("dev@kanso.io");
        long id = jiraId(dev, "ORD-104");
        postJson(dev, worklogs(id), "{\"testingStatus\":\"PASSED\"}").andExpect(status().isForbidden());
        postJson(dev, worklogs(id), "{\"testingActivities\":\"I tested it\"}").andExpect(status().isForbidden());
        postJson(dev, worklogs(id), "{\"validationStatus\":\"VALIDATED\"}").andExpect(status().isForbidden());
        postJson(login("viewer@kanso.io"), worklogs(id), "{\"comments\":\"hello\"}").andExpect(status().isForbidden());

        post(login("tester@kanso.io"), id, Map.of("testingActivities", "Executed all scenarios", "testingStatus", "FAILED"));
        post(login("ba2@kanso.io"), id, Map.of("validationStatus", "VALIDATED"));
        JsonNode jira = getJson(dev, "/api/jiras/" + id);
        assertEquals("FAILED", jira.get("testCaseStatus").asText());
        assertEquals("VALIDATED", jira.get("businessValidationStatus").asText());
    }

    @Test
    void backDatedUpdateDoesNotOverwriteNewerProgress() throws Exception {
        String tester = login("tester@kanso.io");
        long id = jiraId(tester, "ORD-105");
        assertEquals(90, getJson(tester, "/api/jiras/" + id).get("progressPercent").asInt());

        post(tester, id, Map.of("completedToday", "Older note", "progressPercent", 10,
                "entryDate", LocalDate.now().minusDays(3).toString()));
        assertEquals(90, getJson(tester, "/api/jiras/" + id).get("progressPercent").asInt(), "history is kept, current progress is not rolled back");

        post(tester, id, Map.of("completedToday", "Final checks", "progressPercent", 95));
        assertEquals(95, getJson(tester, "/api/jiras/" + id).get("progressPercent").asInt());
    }

    @Test
    void authorsEditTheirOwnUpdatesAndOnlyAdminsDelete() throws Exception {
        String dev = login("dev@kanso.io");
        String dev2 = login("dev2@kanso.io");
        String admin = login("admin@kanso.io");
        long jira = jiraId(dev, "ORD-101");
        long entry = post(dev, jira, Map.of("completedToday", "Typo in thiss text"));

        putJson(dev2, "/api/worklogs/" + entry, "{\"completedToday\":\"Hijacked\"}").andExpect(status().isForbidden());
        putJson(dev, "/api/worklogs/" + entry, "{\"completedToday\":\"Fixed text\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.completedToday").value("Fixed text")).andExpect(jsonPath("$.edited").value(true));
        putJson(dev, "/api/worklogs/" + entry, "{\"completedToday\":\"\"}").andExpect(status().isBadRequest());

        deleteRaw(dev, "/api/worklogs/" + entry).andExpect(status().isForbidden());
        deleteRaw(admin, "/api/worklogs/" + entry).andExpect(status().isNoContent());
        assertFalse(getJson(admin, "/api/jiras/" + jira + "/timeline").toString().contains("Fixed text"));
    }

    @Test
    void raisingABlockerFromAnUpdateCreatesATrackedBlocker() throws Exception {
        String dev2 = login("dev2@kanso.io");
        long id = jiraId(dev2, "ORD-102");
        post(dev2, id, Map.of("blockers", "Waiting for API from Team B", "raiseBlocker", true));

        JsonNode blockers = getJson(dev2, "/api/jiras/" + id + "/blockers");
        assertEquals(1, blockers.size());
        assertEquals("OPEN", blockers.get(0).get("status").asText());
        assertEquals(1, getJson(dev2, "/api/jiras/" + id).get("openBlockers").asInt());
        assertTrue(getJson(login("admin@kanso.io"), "/api/notifications").toString().contains("Team B"));
    }

    @Test
    void recentFeedListsLatestUpdatesAcrossJira() throws Exception {
        JsonNode feed = getJson(login("viewer@kanso.io"), "/api/worklogs/recent?limit=5");
        assertTrue(feed.size() > 0 && feed.size() <= 5);
        assertTrue(feed.get(0).hasNonNull("jiraKey"));
    }
}
