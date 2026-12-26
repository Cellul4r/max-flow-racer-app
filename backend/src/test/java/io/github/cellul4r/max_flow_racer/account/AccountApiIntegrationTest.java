package io.github.cellul4r.max_flow_racer.account;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import io.github.cellul4r.max_flow_racer.support.PostgresContainerTest;

/** Registering for real: HTTP, the use case, Argon2id, the JPA adapter and Postgres. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AccountApiIntegrationTest extends PostgresContainerTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void aPersonRegistersOnceAndOnlyTheHashOfTheirPasswordIsSaved() throws Exception {
        register("Ann@School.com", "blue-river7")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value("ann@school.com"));
        register("ANN@school.com", "red-river8")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errors[0].field").value("email"));

        List<String> hashes = jdbc.queryForList("""
                SELECT password_hash FROM app_users JOIN password_credentials ON user_id = id
                WHERE lower(email) = 'ann@school.com'
                """, String.class);
        assertEquals(1, hashes.size());
        assertTrue(hashes.getFirst().startsWith("$argon2id$"));
        assertFalse(hashes.getFirst().contains("blue-river7"));
    }

    private ResultActions register(String email, String password) throws Exception {
        return mvc.perform(post("/api/accounts").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\": \"%s\", \"password\": \"%s\"}".formatted(email, password)));
    }
}
