package com.kanso;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.Map;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:kanso-test-users;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE")
@AutoConfigureMockMvc
class UserManagementIntegrationTest extends ApiTestSupport {

    private static final String PASSWORD = "Passw0rd!x";

    private String register(String name, String email) throws Exception {
        postJson(null, "/api/auth/register", body(Map.of("name", name, "email", email, "password", PASSWORD)))
                .andExpect(status().isCreated());
        return email;
    }

    private JsonNode userByEmail(String adminToken, String email) throws Exception {
        for (JsonNode user : getJson(adminToken, "/api/users?includeInactive=true")) {
            if (email.equalsIgnoreCase(user.get("email").asText())) {
                return user;
            }
        }
        throw new AssertionError("User " + email + " not found");
    }

    private long approve(String adminToken, String email) throws Exception {
        long id = userByEmail(adminToken, email).get("id").asLong();
        putJson(adminToken, "/api/users/" + id, "{\"status\":\"ACTIVE\"}").andExpect(status().isOk());
        return id;
    }

    @Test
    void registrationCreatesPendingViewerWhoCannotSignInUntilApproved() throws Exception {
        // a role in the request body must be ignored: self-registered users are always Viewers
        postJson(null, "/api/auth/register",
                "{\"name\":\"Eve New\",\"email\":\"eve@kanso.io\",\"password\":\"Passw0rd!x\",\"role\":\"ADMIN\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"));

        // account state is only revealed once the password is right
        loginAttempt("eve@kanso.io", "Passw0rd!x").andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value(containsString("awaiting")));
        loginAttempt("eve@kanso.io", "wrong-password").andExpect(status().isUnauthorized());

        String admin = login("admin@kanso.io");
        JsonNode eve = userByEmail(admin, "eve@kanso.io");
        assertEquals("VIEWER", eve.get("role").asText());
        assertEquals("PENDING", eve.get("status").asText());
        assertTrue(getJson(admin, "/api/notifications").toString().contains("Eve New"), "admins are notified of the request");

        approve(admin, "eve@kanso.io");
        String eveToken = login("eve@kanso.io", PASSWORD);
        getRaw(eveToken, "/api/jiras").andExpect(status().isOk());
        postJson(eveToken, "/api/jiras", "{\"jiraKey\":\"X-1\",\"title\":\"x\",\"projectId\":1}").andExpect(status().isForbidden());
    }

    @Test
    void registrationIsValidatedAndRejectsDuplicates() throws Exception {
        postJson(null, "/api/auth/register", "{\"name\":\"Short\",\"email\":\"short@kanso.io\",\"password\":\"abc\"}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.password").exists());
        postJson(null, "/api/auth/register", "{\"name\":\"Bad\",\"email\":\"not-an-email\",\"password\":\"Passw0rd!x\"}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.email").exists());

        register("Dup One", "dup@kanso.io");
        postJson(null, "/api/auth/register", body(Map.of("name", "Dup Two", "email", "DUP@kanso.io", "password", "Passw0rd!x")))
                .andExpect(status().isConflict());
        postJson(null, "/api/auth/register", body(Map.of("name", "Admin Clone", "email", "admin@kanso.io", "password", "Passw0rd!x")))
                .andExpect(status().isConflict());
    }

    @Test
    void adminChangesRoleDeactivatesAndReactivates() throws Exception {
        String admin = login("admin@kanso.io");
        long id = approve(admin, register("Frank Fresh", "frank@kanso.io"));
        String frank = login("frank@kanso.io", PASSWORD);

        putJson(admin, "/api/users/" + id, "{\"role\":\"DEVELOPER\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("DEVELOPER"));
        boolean assignable = false;
        for (JsonNode user : getJson(frank, "/api/users")) {
            assignable |= "frank@kanso.io".equals(user.get("email").asText());
        }
        assertTrue(assignable, "approved users appear in the assignment lists");

        putJson(admin, "/api/users/" + id, "{\"status\":\"INACTIVE\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("INACTIVE"));
        loginAttempt("frank@kanso.io", "Passw0rd!x").andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value(containsString("deactivated")));
        getRaw(frank, "/api/jiras").andExpect(status().isUnauthorized());

        putJson(admin, "/api/users/" + id, "{\"status\":\"ACTIVE\"}").andExpect(status().isOk());
        getRaw(login("frank@kanso.io", PASSWORD), "/api/jiras").andExpect(status().isOk());

        String audit = getJson(admin, "/api/audit?limit=100").toString();
        assertTrue(audit.contains("USER_APPROVED") && audit.contains("USER_ROLE_CHANGED") && audit.contains("USER_DEACTIVATED"));
    }

    @Test
    void adminCreatedUsersCanSignInImmediately() throws Exception {
        String admin = login("admin@kanso.io");
        postJson(admin, "/api/users", body(Map.of("name", "Gina Tester", "email", "gina@kanso.io",
                "password", "Passw0rd!x", "role", "TESTER"))).andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("ACTIVE"));
        loginAttempt("gina@kanso.io", "Passw0rd!x").andExpect(status().isOk());
    }

    @Test
    void onlyAdminsManageUsers() throws Exception {
        register("Hank Pending", "hank@kanso.io");
        String dev = login("dev@kanso.io");
        String admin = login("admin@kanso.io");
        long id = userByEmail(admin, "hank@kanso.io").get("id").asLong();

        putJson(dev, "/api/users/" + id, "{\"status\":\"ACTIVE\"}").andExpect(status().isForbidden());
        deleteRaw(dev, "/api/users/" + id).andExpect(status().isForbidden());
        getRaw(dev, "/api/users/counts").andExpect(status().isForbidden());
        // non-admins never see pending or inactive users, even when asking for them
        for (JsonNode user : getJson(dev, "/api/users?includeInactive=true")) {
            assertEquals("ACTIVE", user.get("status").asText());
        }
        assertTrue(getJson(admin, "/api/users/counts").get("pending").asLong() >= 1);
    }

    @Test
    void adminCannotDeactivateThemselvesOrChangeOwnRole() throws Exception {
        String admin = login("admin@kanso.io");
        long self = getJson(admin, "/api/auth/me").get("id").asLong();
        putJson(admin, "/api/users/" + self, "{\"status\":\"INACTIVE\"}").andExpect(status().isBadRequest());
        putJson(admin, "/api/users/" + self, "{\"role\":\"VIEWER\"}").andExpect(status().isBadRequest());
    }

    @Test
    void rejectingDeletesPendingRegistrationsOnly() throws Exception {
        String admin = login("admin@kanso.io");
        register("Ivy Spam", "ivy@kanso.io");
        long pending = userByEmail(admin, "ivy@kanso.io").get("id").asLong();
        deleteRaw(admin, "/api/users/" + pending).andExpect(status().isNoContent());
        loginAttempt("ivy@kanso.io", "Passw0rd!x").andExpect(status().isUnauthorized());

        long dev = userByEmail(admin, "dev@kanso.io").get("id").asLong();
        deleteRaw(admin, "/api/users/" + dev).andExpect(status().isBadRequest());
    }

    @Test
    void malformedRequestsAreClientErrorsNotServerErrors() throws Exception {
        String admin = login("admin@kanso.io");
        postJson(admin, "/api/jiras", "{not json").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Malformed or invalid request body"));
        getRaw(admin, "/api/jiras?phase=NOT_A_PHASE").andExpect(status().isBadRequest());
        getRaw(admin, "/api/does-not-exist").andExpect(status().isNotFound());
    }
}
