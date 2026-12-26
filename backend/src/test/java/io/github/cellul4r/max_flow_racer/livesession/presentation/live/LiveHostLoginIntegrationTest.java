package io.github.cellul4r.max_flow_racer.livesession.presentation.live;

import static io.github.cellul4r.max_flow_racer.support.LiveTestClient.seatCookie;
import static io.github.cellul4r.max_flow_racer.support.LiveTestClient.withCookies;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.time.Duration;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import io.github.cellul4r.max_flow_racer.livesession.application.host.CheckHostLoginsUseCase;
import io.github.cellul4r.max_flow_racer.support.Browser;
import io.github.cellul4r.max_flow_racer.support.LiveGameSteps;
import io.github.cellul4r.max_flow_racer.support.LiveGameSteps.Game;
import io.github.cellul4r.max_flow_racer.support.LiveGameSteps.Seat;
import io.github.cellul4r.max_flow_racer.support.LiveTestClient;
import io.github.cellul4r.max_flow_racer.support.LiveTestClient.Connection;
import io.github.cellul4r.max_flow_racer.support.PostgresContainerTest;
import io.github.cellul4r.max_flow_racer.support.TestAccounts;

/**
 * HOST-AUTH HA-4 against the real server, without the development host: the
 * live connection knows a host by the login of their browser, and closes when
 * that login ends. The regular check is switched off in tests, so they run it.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@ActiveProfiles("test")
class LiveHostLoginIntegrationTest extends PostgresContainerTest {
    private static final String PASSWORD = "blue-river7";
    private static final String LOG_IN_FIRST = "Please log in first.";
    private static final String NOT_IN_GAME = "You're not in this game. Enter the game PIN to join.";
    private static final String NOT_YOUR_CHANNEL = "You can't listen to that game.";

    @LocalServerPort
    private int port;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private SimpMessagingTemplate broker;

    @Autowired
    private CheckHostLoginsUseCase checkLogins;

    private final String email = "ann-" + UUID.randomUUID() + "@school.com";
    private Browser ann;
    private Game game;
    private LiveTestClient live;
    private LiveGameSteps steps;

    @BeforeEach
    void annIsLoggedInAndHostsAGame() throws Exception {
        live = new LiveTestClient(port, broker);
        steps = new LiveGameSteps(mvc, jdbc);
        ann = new Browser(mvc);
        ann.register(email, PASSWORD);
        ann.logIn(email, PASSWORD);
        game = steps.launchBy(TestAccounts.withEmail(jdbc, email), 1);
    }

    @Test
    void aHostWhoLoggedInHearsBothChannelsOfTheirGame() throws Exception {
        Connection page = live.hostPage(ann.loginCookie());

        page.listen(LiveTopics.game(game.id()));
        page.listen(LiveTopics.host(game.id()));
        page.disconnect();
    }

    /** The browser sends both cookies with every page, so each page says whose it is. */
    @Test
    void aHostWhoAlsoPlaysIsTheHostOnOnePageAndAPlayerOnTheOther() throws Exception {
        Game played = steps.launch(1);
        Seat seat = steps.join(played, "Ann");

        Connection hostPage = live.hostPage(ann.loginCookie(), seatCookie(seat.cookie()));
        hostPage.listen(LiveTopics.host(game.id()));
        Connection playerPage = live.playerPage(ann.loginCookie(), seatCookie(seat.cookie()));
        playerPage.listen(LiveTopics.game(played.id()));

        playerPage.subscribe(LiveTopics.host(game.id()));
        assertEquals(NOT_YOUR_CHANNEL, playerPage.nextError());
        hostPage.disconnect();
    }

    @Test
    void aHostPageWithoutALoginIsAskedToLogIn() throws Exception {
        Seat seat = steps.join(game, "Alex");

        assertRefused(live.hostPage(), LOG_IN_FIRST);
        assertRefused(live.hostPage(seatCookie(seat.cookie())), LOG_IN_FIRST);
    }

    @Test
    void aLoginAloneMakesNobodyAPlayer() throws Exception {
        assertRefused(live.playerPage(ann.loginCookie()), NOT_IN_GAME);
        assertRefused(live.connect(withCookies(ann.loginCookie()), new StompHeaders()), NOT_IN_GAME);
    }

    @Test
    void aHostCannotListenToAnotherHostsGame() throws Exception {
        Game theirs = steps.launch(1);
        Connection page = live.hostPage(ann.loginCookie());

        page.subscribe(LiveTopics.host(theirs.id()));

        assertEquals(NOT_YOUR_CHANNEL, page.nextError());
        page.awaitClosed();
    }

    @Test
    void loggingOutClosesThePageAndTheHostIsAway() throws Exception {
        Connection page = watchingPage();

        ann.send(post("/api/logout"));
        checkLogins.execute();

        assertClosedAndAway(page);
    }

    @Test
    void anotherDeviceThatChangesThePasswordClosesThePage() throws Exception {
        Connection page = watchingPage();
        var phone = new Browser(mvc);
        phone.logIn(email, PASSWORD);

        phone.changePassword(PASSWORD, "green-lake8");
        checkLogins.execute();

        assertClosedAndAway(page);
    }

    @Test
    void theEndAfterEightHoursClosesThePageAlsoDuringAGame() throws Exception {
        Connection page = watchingPage();

        jdbc.update("UPDATE spring_session SET creation_time = creation_time - ? WHERE principal_name = ?",
                Duration.ofHours(8).toMillis(), Long.toString(game.host()));
        checkLogins.execute();

        assertClosedAndAway(page);
    }

    /** The host explains at the board: the page is open, but it sends no request. */
    @Test
    void aHostStaysLoggedInWhileTheirGameGoesOn() throws Exception {
        Connection page = watchingPage();

        twentyMinutesPassWithoutARequest();
        checkLogins.execute();
        twentyMinutesPassWithoutARequest();
        checkLogins.execute();

        assertTrue(page.isOpen());
        assertEquals(200, ann.whoIsLoggedIn());
        page.disconnect();
    }

    @Test
    void afterTheGameTheThirtyMinutesRunOut() throws Exception {
        Connection page = watchingPage();
        steps.endGame(game);

        twentyMinutesPassWithoutARequest();
        checkLogins.execute();
        assertTrue(page.isOpen());
        twentyMinutesPassWithoutARequest();
        checkLogins.execute();

        assertEquals(LOG_IN_FIRST, page.nextError());
        page.awaitClosed();
    }

    /** This browser gets a new login, and the page connects again by itself. */
    @Test
    void changingThePasswordHereOnlyInterruptsThePage() throws Exception {
        Connection page = watchingPage();

        ann.changePassword(PASSWORD, "green-lake8");
        checkLogins.execute();
        assertClosedAndAway(page);

        watchingPage().disconnect();
    }

    @Test
    void loggingOutLeavesThePlayersConnected() throws Exception {
        Seat seat = steps.join(game, "Ann");
        Connection playerPage = live.playerPage(ann.loginCookie(), seatCookie(seat.cookie()));

        ann.send(post("/api/logout"));
        checkLogins.execute();

        playerPage.listen(LiveTopics.game(game.id()));
        playerPage.disconnect();
    }

    // --- helpers ---

    /** Ann's host page, once the server knows that she is there. */
    private Connection watchingPage() throws Exception {
        Connection page = live.hostPage(ann.loginCookie());
        page.listen(LiveTopics.host(game.id()));
        awaitHostAway(false);
        return page;
    }

    private void assertClosedAndAway(Connection page) throws Exception {
        assertEquals(LOG_IN_FIRST, page.nextError());
        page.awaitClosed();
        awaitHostAway(true);
    }

    private void awaitHostAway(boolean away) throws InterruptedException {
        long until = System.currentTimeMillis() + LiveTestClient.WAIT_SECONDS * 1000;
        while (System.currentTimeMillis() < until) {
            if (away == jdbc.queryForObject("SELECT host_disconnected_at IS NOT NULL FROM game_sessions WHERE id = ?",
                    Boolean.class, game.id())) {
                return;
            }
            Thread.sleep(50);
        }
        throw new AssertionError("The host never counted as " + (away ? "away" : "present"));
    }

    private void twentyMinutesPassWithoutARequest() {
        long millis = Duration.ofMinutes(20).toMillis();
        jdbc.update("""
                UPDATE spring_session SET last_access_time = last_access_time - ?, expiry_time = expiry_time - ?
                WHERE principal_name = ?
                """, millis, millis, Long.toString(game.host()));
    }

    private static void assertRefused(Connection page, String message) throws Exception {
        assertFalse(page.isOpen());
        assertEquals(message, page.nextError());
        page.awaitClosed();
    }
}
