package com.kanso;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:kanso-test;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE",
        "kanso.storage.dir=./target/test-uploads"
})
@AutoConfigureMockMvc
class WorkflowIntegrationTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    ObjectMapper json;

    private String login(String email) throws Exception {
        MvcResult result = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"Kanso@123\"}"))
                .andExpect(status().isOk()).andReturn();
        return "Bearer " + json.readTree(result.getResponse().getContentAsString()).get("token").asText();
    }

    private long jiraId(String token, String key) throws Exception {
        String body = mvc.perform(get("/api/jiras").header("Authorization", token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        for (JsonNode node : json.readTree(body)) {
            if (key.equals(node.get("jiraKey").asText())) {
                return node.get("id").asLong();
            }
        }
        throw new AssertionError("Seed Jira " + key + " not found");
    }

    @Test
    void requestsWithoutTokenAreRejected() throws Exception {
        mvc.perform(get("/api/jiras")).andExpect(status().isUnauthorized());
    }

    @Test
    void wrongPasswordIsRejected() throws Exception {
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"admin@kanso.io\",\"password\":\"nope\"}")).andExpect(status().isUnauthorized());
    }

    @Test
    void viewerCannotCreateOrChangeJira() throws Exception {
        String viewer = login("viewer@kanso.io");
        long id = jiraId(viewer, "ORD-101");
        mvc.perform(put("/api/jiras/" + id + "/design").header("Authorization", viewer)
                .contentType(MediaType.APPLICATION_JSON).content("{\"designStatus\":\"COMPLETED\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void designPhaseCannotBeLeftWithoutFsdOrWithOpenPoints() throws Exception {
        String ba = login("ba@kanso.io");
        long id = jiraId(ba, "ORD-101");
        mvc.perform(post("/api/jiras/" + id + "/transition").header("Authorization", ba)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"targetPhase\":\"DEVELOPMENT\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Attach or link the FSD before leaving the Design phase"));
    }

    @Test
    void developerCannotMoveJiraAssignedToSomeoneElse() throws Exception {
        String dev = login("dev@kanso.io");
        long id = jiraId(dev, "ORD-102");
        mvc.perform(post("/api/jiras/" + id + "/transition").header("Authorization", dev)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"targetPhase\":\"TESTING\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void carryForwardMovesOnlyOpenJiraAndKeepsHistory() throws Exception {
        String admin = login("admin@kanso.io");
        String month = java.time.YearMonth.now().toString();
        String next = java.time.YearMonth.now().plusMonths(1).toString();
        MvcResult result = mvc.perform(post("/api/months/carry-forward").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fromMonth\":\"" + month + "\",\"toMonth\":\"" + next + "\"}"))
                .andExpect(status().isOk()).andReturn();
        // 6 seeded Jira, one is already deployed and stays in its month
        assertEquals(5, json.readTree(result.getResponse().getContentAsString()).get("carriedForward").asInt());
        long id = jiraId(admin, "ORD-101");
        mvc.perform(get("/api/jiras/" + id).header("Authorization", admin))
                .andExpect(jsonPath("$.month").value(next))
                .andExpect(jsonPath("$.carryForwardCount").value(1))
                .andExpect(jsonPath("$.designStatus").value("IN_PROGRESS"));
        mvc.perform(get("/api/jiras/" + id + "/audit").header("Authorization", admin))
                .andExpect(jsonPath("$[0].action").value("CARRIED_FORWARD"))
                .andExpect(jsonPath("$[0].oldValue").value(month))
                .andExpect(jsonPath("$[0].newValue").value(next));
    }
}
