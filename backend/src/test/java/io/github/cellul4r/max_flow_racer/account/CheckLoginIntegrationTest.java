package io.github.cellul4r.max_flow_racer.account;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.session.Session;
import org.springframework.session.SessionRepository;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import io.github.cellul4r.max_flow_racer.account.application.CheckLoginUseCase;
import io.github.cellul4r.max_flow_racer.account.infrastructure.persistence.SpringSessionLoginsAdapter;
import io.github.cellul4r.max_flow_racer.support.Browser;
import io.github.cellul4r.max_flow_racer.support.PostgresContainerTest;
import io.github.cellul4r.max_flow_racer.support.TestAccounts;

/** HOST-AUTH HA-4: a real login, asked for by its ID, as a live connection does that sends no requests. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CheckLoginIntegrationTest extends PostgresContainerTest {
    private static final String PASSWORD = "blue-river7";
    private static final Duration TWENTY_MINUTES = Duration.ofMinutes(20);

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private CheckLoginUseCase check;

    @Autowired
    private SessionRepository<? extends Session> sessions;

    private final String email = "check-" + UUID.randomUUID() + "@school.com";
    private Browser laptop;
    private String login;

    @BeforeEach
    void someoneLogsIn() throws Exception {
        laptop = new Browser(mvc);
        laptop.register(email, PASSWORD);
        laptop.logIn(email, PASSWORD);
        login = jdbc.queryForObject("SELECT session_id FROM spring_session WHERE principal_name = ?", String.class,
                Long.toString(TestAccounts.withEmail(jdbc, email)));
    }

    @Test
    void loggingOutEndsIt() throws Exception {
        assertTrue(check.isLoggedIn(login));

        laptop.send(post("/api/logout"));

        assertFalse(check.isLoggedIn(login));
    }

    @Test
    void anotherDeviceThatChangesThePasswordEndsIt() throws Exception {
        var phone = new Browser(mvc);
        phone.logIn(email, PASSWORD);

        phone.changePassword(PASSWORD, "green-lake8");

        assertFalse(check.isLoggedIn(login));
    }

    @Test
    void thirtyMinutesWithoutActivityEndIt() {
        lastActiveEarlier(Duration.ofMinutes(31));

        assertFalse(check.isLoggedIn(login));
        assertFalse(check.keepLoggedIn(login));
    }

    @Test
    void eightHoursEndItAlsoWhenItWasActive() {
        startedEarlier(Duration.ofHours(8));

        assertFalse(check.isLoggedIn(login));
        assertFalse(check.keepLoggedIn(login));
    }

    @Test
    void anExtendedLoginGoesOnUntilTenHours() throws Exception {
        laptop.send(post("/api/login/extend"));

        startedEarlier(Duration.ofHours(9));
        assertTrue(check.isLoggedIn(login));

        startedEarlier(Duration.ofHours(1));
        assertFalse(check.isLoggedIn(login));
    }

    @Test
    void keepingItStartsTheThirtyMinutesAgain() {
        lastActiveEarlier(TWENTY_MINUTES);
        assertTrue(check.keepLoggedIn(login));
        lastActiveEarlier(TWENTY_MINUTES);

        assertTrue(check.isLoggedIn(login));
    }

    @Test
    void askingDoesNotStartThemAgain() {
        lastActiveEarlier(TWENTY_MINUTES);
        assertTrue(check.isLoggedIn(login));
        lastActiveEarlier(TWENTY_MINUTES);

        assertFalse(check.isLoggedIn(login));
    }

    @Test
    void aLoginThatEndsWhileItIsBeingKeptStaysEnded() {
        var endsInTheMiddle = new SpringSessionLoginsAdapter<>(new EndsAfterFinding<>(sessions));

        endsInTheMiddle.activeAt(login, Instant.now());

        assertFalse(check.isLoggedIn(login));
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM spring_session WHERE session_id = ?", Integer.class,
                login));
    }

    private void lastActiveEarlier(Duration by) {
        jdbc.update("""
                UPDATE spring_session SET last_access_time = last_access_time - ?, expiry_time = expiry_time - ?
                WHERE session_id = ?
                """, by.toMillis(), by.toMillis(), login);
    }

    private void startedEarlier(Duration by) {
        jdbc.update("UPDATE spring_session SET creation_time = creation_time - ? WHERE session_id = ?", by.toMillis(),
                login);
    }

    /** Someone logs out just after the login was read and before it is saved again. */
    private record EndsAfterFinding<S extends Session>(SessionRepository<S> saved) implements SessionRepository<S> {
        @Override
        public S createSession() {
            return saved.createSession();
        }

        @Override
        public void save(S session) {
            saved.save(session);
        }

        @Override
        public S findById(String id) {
            S found = saved.findById(id);
            saved.deleteById(id);
            return found;
        }

        @Override
        public void deleteById(String id) {
            saved.deleteById(id);
        }
    }
}
