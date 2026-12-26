package io.github.cellul4r.max_flow_racer.account;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import io.github.cellul4r.max_flow_racer.support.PostgresContainerTest;
import jakarta.servlet.http.Cookie;

/** Logging in and out for real: HTTP, the signed cookie, Spring Security, Spring Session and Postgres. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class LoginApiIntegrationTest extends PostgresContainerTest {
    private static final String COOKIE = "__Host-mfr_login";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void afterLoggingInTheBrowserIsKnown() throws Exception {
        register("known@school.com");

        whoIsLoggedIn(logIn("Known@School.com"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.email").value("known@school.com"));
    }

    /**
     * HttpOnly keeps page scripts from reading it, Secure keeps it off plain
     * HTTP, and SameSite=Lax keeps it out of other sites' POSTs. The name's
     * __Host- makes browsers refuse one that another subdomain has set. It has
     * no end date: how long a login lasts is up to the server.
     */
    @Test
    void theCookieHasEveryProtectionThatBrowsersOffer() throws Exception {
        register("flags@school.com");
        String cookie = sent(login("flags@school.com", "blue-river7")).getHeader("Set-Cookie");

        assertNotNull(cookie);
        List<String> parts = List.of(cookie.split("; "));
        assertEquals(COOKIE, parts.getFirst().split("=")[0]);
        assertEquals(Set.of("Path=/", "Secure", "HttpOnly", "SameSite=Lax"),
                Set.copyOf(parts.subList(1, parts.size())));
    }

    /** The hacker test: whoever can read the database, or a backup of it, finds the ID but not the signature. */
    @Test
    void aLoginCopiedFromTheDatabaseIsWorthless() throws Exception {
        register("copied@school.com");
        String signed = logIn("copied@school.com").getValue();
        String savedId = loginsOf("copied@school.com").getFirst();

        assertNotEquals(savedId, signed);
        assertEquals(savedId, signed.substring(0, signed.lastIndexOf('.')));
        for (String madeUp : List.of(savedId, savedId + ".", savedId + "." + "A".repeat(43))) {
            whoIsLoggedIn(new Cookie(COOKIE, madeUp)).andExpect(status().isUnauthorized());
        }
    }

    /** So an ID that someone knew before the login is worthless after it (session fixation). */
    @Test
    void everyLoginGetsANewIdAndEndsTheOldOneOfThisBrowser() throws Exception {
        register("again@school.com");
        Cookie first = logIn("again@school.com");

        Cookie second = sent(login("again@school.com", "blue-river7").cookie(first)).getCookie(COOKIE);

        assertNotNull(second, "no new login cookie");
        assertNotEquals(first.getValue(), second.getValue());
        whoIsLoggedIn(first).andExpect(status().isUnauthorized());
        whoIsLoggedIn(second).andExpect(status().isOk());
    }

    @Test
    void aWrongPasswordGivesNoCookieAndLeavesTheLoginAlone() throws Exception {
        register("typo@school.com");
        Cookie login = logIn("typo@school.com");

        mvc.perform(login("typo@school.com", "blue-river8").cookie(login))
                .andExpect(status().isUnauthorized())
                .andExpect(header().doesNotExist("Set-Cookie"));

        whoIsLoggedIn(login).andExpect(status().isOk());
    }

    @Test
    void afterLoggingOutTheOldCookieIsRefused() throws Exception {
        register("out@school.com");
        Cookie login = logIn("out@school.com");

        MockHttpServletResponse answer = sent(post("/api/logout").cookie(login));

        assertEquals(204, answer.getStatus());
        assertEquals("", answer.getCookie(COOKIE).getValue());
        assertEquals(0, answer.getCookie(COOKIE).getMaxAge());
        whoIsLoggedIn(login).andExpect(status().isUnauthorized());
        assertEquals(List.of(), loginsOf("out@school.com"));
    }

    @Test
    void loggingOutWithoutALoginIsFine() throws Exception {
        mvc.perform(post("/api/logout"))
                .andExpect(status().isNoContent()).andExpect(header().doesNotExist("Set-Cookie"));
    }

    @Test
    void loggingOutOnThePhoneKeepsTheLaptopLoggedIn() throws Exception {
        register("devices@school.com");
        Cookie laptop = logIn("devices@school.com");
        Cookie phone = logIn("devices@school.com");
        assertEquals(2, loginsOf("devices@school.com").size());

        mvc.perform(post("/api/logout").cookie(phone));

        whoIsLoggedIn(phone).andExpect(status().isUnauthorized());
        whoIsLoggedIn(laptop).andExpect(status().isOk());
    }

    /** The IDs of an account's logins. They are saved under the account's ID: an email can be too long for the column. */
    private List<String> loginsOf(String email) {
        return jdbc.queryForList("""
                SELECT session_id FROM spring_session
                WHERE principal_name = (SELECT CAST(id AS text) FROM app_users WHERE email = ?)
                """, String.class, email);
    }

    private void register(String email) throws Exception {
        mvc.perform(json(post("/api/accounts"), email, "blue-river7")).andExpect(status().isCreated());
    }

    private Cookie logIn(String email) throws Exception {
        Cookie login = sent(login(email, "blue-river7")).getCookie(COOKIE);
        assertNotNull(login, "no login cookie");
        return login;
    }

    private ResultActions whoIsLoggedIn(Cookie login) throws Exception {
        return mvc.perform(get("/api/accounts/me").cookie(login));
    }

    private MockHttpServletResponse sent(MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request).andReturn().getResponse();
    }

    private static MockHttpServletRequestBuilder login(String email, String password) {
        return json(post("/api/login"), email, password);
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String email,
            String password) {
        return request.contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\": \"%s\", \"password\": \"%s\"}".formatted(email, password));
    }
}
