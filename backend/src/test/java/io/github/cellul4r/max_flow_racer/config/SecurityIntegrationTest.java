package io.github.cellul4r.max_flow_racer.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationContext;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import io.github.cellul4r.max_flow_racer.support.PostgresContainerTest;

/** Spring Security stands in front of every controller, and until HA-3 it lets every visitor through. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SecurityIntegrationTest extends PostgresContainerTest {
    private static final MockHttpServletRequestBuilder UNKNOWN_PIN = get("/api/join-codes/000000");
    private static final MockHttpServletRequestBuilder MY_ACCOUNT = get("/api/accounts/me");

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ApplicationContext context;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void aVisitorCanReadWithoutALogin() throws Exception {
        mvc.perform(UNKNOWN_PIN).andExpect(status().isNotFound()).andExpect(jsonPath("$.message").isNotEmpty());
    }

    /** Spring Security refuses every POST without a CSRF token by default; the tokens come with SEC-1. */
    @Test
    void aVisitorCanSendWithoutALogin() throws Exception {
        mvc.perform(wrongRegistration()).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.length()").value(2));
    }

    @Test
    void springSecurityAddsNoPagesOfItsOwn() throws Exception {
        for (var page : new MockHttpServletRequestBuilder[] {get("/login"), get("/logout"), post("/logout")}) {
            mvc.perform(page).andExpect(status().isNotFound()).andExpect(jsonPath("$.message").isNotEmpty());
        }
    }

    /** Without accounts of its own, Spring Boot makes one up and prints its password in the log. */
    @Test
    void thereIsNoMadeUpUser() {
        assertEquals(Map.of(), context.getBeansOfType(UserDetailsService.class));
    }

    @Test
    void onlySomeoneWhoIsLoggedInHasAnAccountToSee() throws Exception {
        mvc.perform(MY_ACCOUNT).andExpect(status().isUnauthorized())
                .andExpect(content().json("{\"message\": \"Please log in first.\"}", JsonCompareMode.STRICT));
    }

    /**
     * Only a login is remembered, so players and visitors cost the database
     * nothing. By default Spring Security would save a session for everyone
     * it refuses, to remember which page they wanted.
     */
    @Test
    void visitingLeavesNoCookieAndNoSession() throws Exception {
        int before = savedSessions();

        mvc.perform(UNKNOWN_PIN).andExpect(header().doesNotExist("Set-Cookie"));
        mvc.perform(wrongRegistration()).andExpect(header().doesNotExist("Set-Cookie"));
        mvc.perform(MY_ACCOUNT).andExpect(header().doesNotExist("Set-Cookie"));

        assertEquals(before, savedSessions());
    }

    private static MockHttpServletRequestBuilder wrongRegistration() {
        return post("/api/accounts").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\": \"ann\", \"password\": \"short\"}");
    }

    private int savedSessions() {
        return jdbc.queryForObject("SELECT count(*) FROM spring_session", Integer.class);
    }
}
