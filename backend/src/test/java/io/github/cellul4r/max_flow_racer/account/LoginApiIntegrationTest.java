package io.github.cellul4r.max_flow_racer.account;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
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

import com.jayway.jsonpath.JsonPath;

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
        register("known.browser@school.com");

        whoIsLoggedIn(logIn("Known.Browser@School.com"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.email").value("known.browser@school.com"));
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
        register("two.devices@school.com");
        Cookie laptop = logIn("two.devices@school.com");
        Cookie phone = logIn("two.devices@school.com");
        assertEquals(2, loginsOf("two.devices@school.com").size());

        mvc.perform(post("/api/logout").cookie(phone));

        whoIsLoggedIn(phone).andExpect(status().isUnauthorized());
        whoIsLoggedIn(laptop).andExpect(status().isOk());
    }

    @Test
    void aLoginEndsAfterThirtyMinutesWithoutActivity() throws Exception {
        register("idle@school.com");
        Cookie login = logIn("idle@school.com");

        letTimePass("idle@school.com", Duration.ofMinutes(29));
        whoIsLoggedIn(login).andExpect(status().isOk());
        letTimePass("idle@school.com", Duration.ofMinutes(30));
        whoIsLoggedIn(login).andExpect(status().isUnauthorized());
    }

    /** Also to a URL that is open to everyone: the person is there, whatever their page asks for. */
    @Test
    void anyRequestStartsTheThirtyMinutesAgain() throws Exception {
        register("active@school.com");
        Cookie login = logIn("active@school.com");

        letTimePass("active@school.com", Duration.ofMinutes(20));
        mvc.perform(get("/api/join-codes/000000").cookie(login)).andExpect(status().isNotFound());
        letTimePass("active@school.com", Duration.ofMinutes(20));

        whoIsLoggedIn(login).andExpect(status().isOk());
    }

    @Test
    void afterEightHoursAnActiveLoginEndsToo() throws Exception {
        register("eight@school.com");
        Cookie login = logIn("eight@school.com");
        letActiveTimePass("eight@school.com", Duration.ofMinutes(7 * 60 + 59));
        whoIsLoggedIn(login).andExpect(status().isOk());

        letActiveTimePass("eight@school.com", Duration.ofMinutes(1));
        MockHttpServletResponse answer = whoIsLoggedIn(login).andReturn().getResponse();

        assertEquals(401, answer.getStatus());
        assertEquals(0, answer.getCookie(COOKIE).getMaxAge());
        assertEquals(List.of(), loginsOf("eight@school.com"));
    }

    @Test
    void anExtendedLoginLastsTenHoursAndNoLonger() throws Exception {
        register("ten@school.com");
        Cookie login = logIn("ten@school.com");
        letActiveTimePass("ten@school.com", Duration.ofMinutes(7 * 60 + 55));
        mvc.perform(post("/api/login/extend").cookie(login))
                .andExpect(status().isOk()).andExpect(jsonPath("$.canExtend").value(false));

        letActiveTimePass("ten@school.com", Duration.ofMinutes(2 * 60));
        whoIsLoggedIn(login).andExpect(status().isOk());
        mvc.perform(post("/api/login/extend").cookie(login)).andExpect(status().isOk());
        letActiveTimePass("ten@school.com", Duration.ofMinutes(5));

        whoIsLoggedIn(login).andExpect(status().isUnauthorized());
    }

    @Test
    void onlyALoginThatStillRunsCanBeExtended() throws Exception {
        register("late@school.com");
        Cookie login = logIn("late@school.com");
        letActiveTimePass("late@school.com", Duration.ofHours(8));

        mvc.perform(post("/api/login/extend").cookie(login)).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/login/extend")).andExpect(status().isUnauthorized());
    }

    @Test
    void loggingInAgainGivesEightNewHours() throws Exception {
        register("new-hours@school.com");
        Cookie first = logIn("new-hours@school.com");
        letActiveTimePass("new-hours@school.com", Duration.ofHours(7));

        String answer = sent(login("new-hours@school.com", "blue-river7").cookie(first)).getContentAsString();

        Duration left = Duration.between(Instant.parse(JsonPath.read(answer, "$.serverTime")),
                Instant.parse(JsonPath.read(answer, "$.loginEndsAt")));
        assertTrue(left.compareTo(Duration.ofHours(8)) <= 0 && left.compareTo(Duration.ofMinutes(479)) > 0,
                "left: " + left);
        assertEquals(true, JsonPath.read(answer, "$.canExtend"));
    }

    /** Nobody asked for anything in this time. Moves the login's times back, as Spring Session saved them. */
    private void letTimePass(String email, Duration time) {
        letActiveTimePass(email, time);
        jdbc.update("""
                UPDATE spring_session SET last_access_time = last_access_time - ?, expiry_time = expiry_time - ?
                WHERE session_id = ?
                """, time.toMillis(), time.toMillis(), loginsOf(email).getFirst());
    }

    /** The person was active all the time, so only the login's start is longer ago. */
    private void letActiveTimePass(String email, Duration time) {
        jdbc.update("UPDATE spring_session SET creation_time = creation_time - ? WHERE session_id = ?",
                time.toMillis(), loginsOf(email).getFirst());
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
