package com.kanso;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Helpers shared by the API integration tests. Seeded demo users all use the password Kanso@123. */
abstract class ApiTestSupport {

    @Autowired
    protected MockMvc mvc;
    @Autowired
    protected ObjectMapper json;

    protected ResultActions loginAttempt(String email, String password) throws Exception {
        return mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("email", email, "password", password))));
    }

    /** Returns an Authorization header value for the given user. */
    protected String login(String email, String password) throws Exception {
        String body = loginAttempt(email, password).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return "Bearer " + json.readTree(body).get("token").asText();
    }

    /** Signs in a seeded demo user (all share the password Kanso@123). */
    protected String login(String email) throws Exception {
        return login(email, "Kanso@123");
    }

    protected JsonNode getJson(String token, String url) throws Exception {
        return json.readTree(mvc.perform(get(url).header("Authorization", token)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
    }

    protected ResultActions getRaw(String token, String url) throws Exception {
        return request(get(url), token, null);
    }

    protected ResultActions postJson(String token, String url, String body) throws Exception {
        return request(post(url), token, body);
    }

    protected ResultActions putJson(String token, String url, String body) throws Exception {
        return request(put(url), token, body);
    }

    protected ResultActions deleteRaw(String token, String url) throws Exception {
        return request(delete(url), token, null);
    }

    protected String body(Map<String, ?> values) throws Exception {
        return json.writeValueAsString(values);
    }

    private ResultActions request(MockHttpServletRequestBuilder builder, String token, String body) throws Exception {
        if (token != null) {
            builder.header("Authorization", token);
        }
        if (body != null) {
            builder.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        return mvc.perform(builder);
    }

    protected long jiraId(String token, String key) throws Exception {
        for (JsonNode node : getJson(token, "/api/jiras")) {
            if (key.equals(node.get("jiraKey").asText())) {
                return node.get("id").asLong();
            }
        }
        throw new AssertionError("Jira " + key + " not found");
    }

    protected ResultActions upload(String token, String url, String fileName, byte[] content, String... params) throws Exception {
        var builder = multipart(url).file(new MockMultipartFile("file", fileName, "application/octet-stream", content));
        for (int i = 0; i + 1 < params.length; i += 2) {
            builder.param(params[i], params[i + 1]);
        }
        if (token != null) {
            builder.header("Authorization", token);
        }
        return mvc.perform(builder);
    }
}
