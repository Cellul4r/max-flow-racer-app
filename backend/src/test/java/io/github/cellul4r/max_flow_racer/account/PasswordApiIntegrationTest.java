package io.github.cellul4r.max_flow_racer.account;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;

import io.github.cellul4r.max_flow_racer.support.Browser;
import io.github.cellul4r.max_flow_racer.support.PostgresContainerTest;
import io.github.cellul4r.max_flow_racer.support.TestInbox;

/** Changing the password for real: HTTP, the login cookie, Spring Security, Spring Session and Postgres. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PasswordApiIntegrationTest extends PostgresContainerTest {
    private static final String OLD = "blue-river7";
    private static final String NEW = "green-lake8";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    private Browser laptop;
    private Browser phone;

    @BeforeEach
    void openTwoBrowsers() {
        laptop = new Browser(mvc);
        phone = new Browser(mvc);
    }

    @Test
    void changingThePasswordLogsOutEveryOtherDevice() throws Exception {
        register("devices@school.com");
        laptop.logIn("devices@school.com", OLD);
        phone.logIn("devices@school.com", OLD);

        assertEquals(200, laptop.changePassword(OLD, NEW));

        assertEquals(401, phone.whoIsLoggedIn());
        assertEquals(200, laptop.whoIsLoggedIn());
    }

    /** So a stolen copy of the cookie is worthless too, not only the logins on other devices. */
    @Test
    void theOldCookieOfThisBrowserIsWorthless() throws Exception {
        register("cookie@school.com");
        laptop.logIn("cookie@school.com", OLD);
        Browser thief = laptop.thief();

        laptop.changePassword(OLD, NEW);

        assertNotEquals(thief.cookieValue(), laptop.cookieValue());
        assertEquals(401, thief.whoIsLoggedIn());
    }

    @Test
    void afterwardsOnlyTheNewPasswordWorks() throws Exception {
        register("next@school.com");
        laptop.logIn("next@school.com", OLD);

        laptop.changePassword(OLD, NEW);

        assertEquals(401, phone.logIn("next@school.com", OLD));
        assertEquals(200, phone.logIn("next@school.com", NEW));
    }

    @Test
    void theOwnerGetsAnEmailAboutTheChange() throws Exception {
        register("told@school.com");
        laptop.logIn("told@school.com", OLD);

        laptop.changePassword(OLD, NEW);

        String text = TestInbox.shared().await("told@school.com", "password was changed").text();
        assertFalse(text.contains(OLD) || text.contains(NEW), text);
    }

    @Test
    void aWrongCurrentPasswordChangesNothing() throws Exception {
        register("wrong@school.com");
        laptop.logIn("wrong@school.com", OLD);
        phone.logIn("wrong@school.com", OLD);

        assertEquals(400, laptop.changePassword("blue-river8", NEW));

        assertEquals(200, laptop.whoIsLoggedIn());
        assertEquals(200, phone.whoIsLoggedIn());
        assertEquals(200, phone.logIn("wrong@school.com", OLD));
    }

    @Test
    void otherHostsStayLoggedIn() throws Exception {
        register("ann.changes@school.com");
        register("ben@school.com");
        laptop.logIn("ann.changes@school.com", OLD);
        phone.logIn("ben@school.com", OLD);

        laptop.changePassword(OLD, NEW);

        assertEquals(200, phone.whoIsLoggedIn());
    }

    /** The password was just typed, so this is a login like any other. */
    @Test
    void thisBrowserHasEightNewHoursEvenWhenItWasExtendedBefore() throws Exception {
        register("hours@school.com");
        laptop.logIn("hours@school.com", OLD);
        laptop.send(post("/api/login/extend"));
        jdbc.update("""
                UPDATE spring_session SET creation_time = creation_time - ?
                WHERE principal_name = (SELECT CAST(id AS text) FROM app_users WHERE email = 'hours@school.com')
                """, Duration.ofHours(9).toMillis());

        laptop.changePassword(OLD, NEW);

        String answer = laptop.send(get("/api/accounts/me")).getContentAsString();
        Duration left = Duration.between(Instant.parse(JsonPath.read(answer, "$.serverTime")),
                Instant.parse(JsonPath.read(answer, "$.loginEndsAt")));
        assertEquals(8, Math.round(left.toSeconds() / 3600.0), "hours left");
        assertEquals(true, JsonPath.read(answer, "$.canExtend"));
    }

    @Test
    void withoutALoginThereIsNoPasswordToChange() throws Exception {
        assertEquals(401, laptop.changePassword(OLD, NEW));
    }

    private void register(String email) throws Exception {
        assertEquals(201, new Browser(mvc).register(email, OLD));
    }
}
