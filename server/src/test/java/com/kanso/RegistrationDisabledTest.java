package com.kanso;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:kanso-test-reg-off;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE",
        "kanso.registration.enabled=false"
})
@AutoConfigureMockMvc
class RegistrationDisabledTest extends ApiTestSupport {

    @Test
    void signUpIsRefusedAndAdvertisedAsDisabled() throws Exception {
        postJson(null, "/api/auth/register", "{\"name\":\"Late\",\"email\":\"late@kanso.io\",\"password\":\"Passw0rd!x\"}")
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.message").value(containsString("disabled")));
        getRaw(null, "/api/auth/options").andExpect(status().isOk()).andExpect(jsonPath("$.registrationEnabled").value(false));

        String admin = login("admin@kanso.io");
        assertFalse(getJson(admin, "/api/users?includeInactive=true").toString().contains("late@kanso.io"));
    }
}
