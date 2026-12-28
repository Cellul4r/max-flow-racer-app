package io.github.cellul4r.max_flow_racer.config.limits;

import static io.github.cellul4r.max_flow_racer.support.Browser.json;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import io.github.cellul4r.max_flow_racer.support.LiveGameSteps;
import io.github.cellul4r.max_flow_racer.support.LiveGameSteps.Game;
import io.github.cellul4r.max_flow_racer.support.PostgresContainerTest;
import io.github.cellul4r.max_flow_racer.support.PretendGoogle;
import io.github.cellul4r.max_flow_racer.support.TestAccounts;
import io.github.cellul4r.max_flow_racer.support.TestInbox;

/**
 * The limits switched on as on a real server, with its numbers for 5 classes
 * behind one address (SEC-4): HTTP, Spring Security, Postgres and the emails.
 * Each test comes from an address of its own, so they don't slow down each
 * other.
 */
@SpringBootTest(properties = {"max-flow-racer.limits.enabled=true",
        "GOOGLE_CLIENT_ID=" + PretendGoogle.CLIENT_ID, "GOOGLE_CLIENT_SECRET=" + PretendGoogle.CLIENT_SECRET})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@ExtendWith(OutputCaptureExtension.class)
class RequestLimitsIntegrationTest extends PostgresContainerTest {
    private static final int CLASSES = 5;
    private static final int PLAYERS_IN_A_CLASS = 25;
    private static final String PASSWORD = "blue-river7";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    private LiveGameSteps steps;

    @BeforeEach
    void setUp() {
        steps = new LiveGameSteps(mvc, jdbc);
    }

    /** A school that starts 5 games at the same moment must never notice the limits. */
    @Test
    void fiveClassesJoinAtTheSameMomentFromOneAddress() throws Exception {
        List<Callable<List<Integer>>> players = new ArrayList<>();
        var together = new CountDownLatch(CLASSES * PLAYERS_IN_A_CLASS);
        for (int i = 0; i < CLASSES; i++) {
            Game game = steps.launch(1);
            for (int player = 1; player <= PLAYERS_IN_A_CLASS; player++) {
                String nickname = "Player " + player;
                players.add(() -> {
                    together.countDown();
                    together.await();
                    return List.of(send("198.51.100.1", checkPin(game.pin())).getStatus(),
                            send("198.51.100.1", join(game.pin(), nickname)).getStatus());
                });
            }
        }

        try (ExecutorService school = Executors.newFixedThreadPool(players.size())) {
            for (Future<List<Integer>> answers : school.invokeAll(players)) {
                assertEquals(List.of(204, 201), answers.get());
            }
        }
    }

    @Test
    void aGuesserIsStoppedAndCannotPretendToBeSomeoneElse() throws Exception {
        Game game = steps.launch(1);
        for (int guess = 0; guess < CLASSES * PLAYERS_IN_A_CLASS; guess++) {
            assertEquals(404, send("198.51.100.2", checkPin(unused(guess))).getStatus());
        }
        // The bucket gets a new token every 6 seconds, which this test may need for a few of its guesses.
        int more = 0;
        while (send("198.51.100.2", checkPin(unused(more))).getStatus() != 429) {
            more++;
            assertTrue(more < 25, "the guesser is never stopped");
        }

        for (String header : List.of("X-Forwarded-For", "Forwarded", "X-Real-IP")) {
            String madeUp = header.equals("Forwarded") ? "for=203.0.113.99" : "203.0.113.99";
            assertEquals(429, send("198.51.100.2", checkPin(unused(0)).header(header, madeUp)).getStatus(), header);
        }
        assertEquals(429, send("198.51.100.2", join(unused(0), "Guesser")).getStatus());
        assertEquals(204, send("198.51.100.3", checkPin(game.pin())).getStatus());
    }

    @Test
    void aFloodOfRegistrationsEndsAndForgottenPasswordsStillWork(CapturedOutput log) throws Exception {
        List<String> strangers = IntStream.rangeClosed(1, 30).mapToObj(i -> "flood-" + i + "@school.com").toList();
        for (String stranger : strangers) {
            assertEquals(201, send("198.51.100.4", register(stranger)).getStatus());
        }

        assertEquals(429, send("198.51.100.4", register("flood-31@school.com")).getStatus());
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM app_users WHERE email = 'flood-31@school.com'",
                Integer.class));

        assertEquals(204, send("198.51.100.5", forgotPassword(strangers.getFirst())).getStatus());
        TestInbox.shared().await(strangers.getFirst(), "Choose a new");
        int confirmations = awaitConfirmations(strangers, log);
        assertTrue(confirmations > 0 && confirmations <= 25, confirmations + " of 30 got an email, not at most 25");
    }

    /** Otherwise the limit would tell who has an account. */
    @Test
    void askingForANewPasswordAnswersEveryoneAlikeAlsoOverTheLimit() throws Exception {
        String known = jdbc.queryForObject("SELECT email FROM app_users WHERE id = ?", String.class,
                TestAccounts.newHost(jdbc));
        String unknown = "nobody-" + known;
        assertEquals(described(send("198.51.100.6", forgotPassword(known))),
                described(send("198.51.100.6", forgotPassword(unknown))));
        for (int i = 0; i < 28; i++) {
            assertEquals(204, send("198.51.100.6", forgotPassword(unknown)).getStatus());
        }

        MockHttpServletResponse refused = send("198.51.100.6", forgotPassword(known));

        assertEquals(429, refused.getStatus());
        assertEquals(refused.getContentAsString(),
                send("198.51.100.6", forgotPassword(unknown)).getContentAsString());
    }

    @Test
    void clickingOnGoogleAgainAndAgainSavesOnlySoManyRows() throws Exception {
        int before = savedSessions();
        for (int click = 0; click < 30; click++) {
            assertTrue(send("198.51.100.7", get("/api/login/google")).getRedirectedUrl()
                    .startsWith("https://accounts.google.com/"));
        }

        for (int click = 0; click < 10; click++) {
            assertEquals("http://localhost:5173/login?google=try-later",
                    send("198.51.100.7", get("/api/login/google")).getRedirectedUrl());
        }

        assertEquals(30, savedSessions() - before);
    }

    private MockHttpServletResponse send(String address, MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.with(sent -> {
            sent.setRemoteAddr(address);
            return sent;
        })).andReturn().getResponse();
    }

    private static MockHttpServletRequestBuilder checkPin(String pin) {
        return get("/api/join-codes/" + pin);
    }

    private static MockHttpServletRequestBuilder join(String pin, String nickname) {
        return json(post("/api/seats"), "joinCode", pin, "nickname", nickname);
    }

    private static MockHttpServletRequestBuilder register(String email) {
        return json(post("/api/accounts"), "email", email, "password", PASSWORD);
    }

    private static MockHttpServletRequestBuilder forgotPassword(String email) {
        return json(post("/api/forgot-password"), "email", email);
    }

    /** A game PIN that no open game has. */
    private String unused(int number) {
        return jdbc.queryForObject("""
                SELECT lpad(pin::text, 6, '0') FROM generate_series(0, 9999) AS pin
                WHERE lpad(pin::text, 6, '0') NOT IN (SELECT join_code FROM game_sessions)
                ORDER BY pin LIMIT 1 OFFSET ?
                """, String.class, number);
    }

    private static List<Object> described(MockHttpServletResponse answer) throws Exception {
        return List.of(answer.getStatus(), answer.getContentAsString(), answer.getHeaderNames());
    }

    /**
     * How many of them got their email, once the log explains all the others.
     * The hosts of the other tests may have used up some of the site's emails
     * before.
     */
    private static int awaitConfirmations(List<String> receivers, CapturedOutput log) throws InterruptedException {
        int arrived = 0;
        long notSent = 0;
        for (int tries = 0; tries < 100; tries++) {
            arrived = receivers.stream().mapToInt(receiver -> (int) TestInbox.shared().emailsTo(receiver).stream()
                    .filter(email -> email.subject().contains("confirm your email")).count()).sum();
            notSent = log.getOut().lines()
                    .filter(line -> line.contains("Not sent: confirmation email (too many")).count();
            if (arrived + notSent >= receivers.size()) {
                return arrived;
            }
            Thread.sleep(100);
        }
        return fail(arrived + " emails arrived and " + notSent + " were not sent, of " + receivers.size());
    }

    private int savedSessions() {
        return jdbc.queryForObject("SELECT count(*) FROM spring_session", Integer.class);
    }
}
