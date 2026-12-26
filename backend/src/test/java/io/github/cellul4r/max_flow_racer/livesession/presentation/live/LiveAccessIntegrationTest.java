package io.github.cellul4r.max_flow_racer.livesession.presentation.live;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
import org.springframework.web.socket.WebSocketHttpHeaders;

import io.github.cellul4r.max_flow_racer.support.Browser;
import io.github.cellul4r.max_flow_racer.support.LiveGameSteps;
import io.github.cellul4r.max_flow_racer.support.LiveGameSteps.Game;
import io.github.cellul4r.max_flow_racer.support.LiveGameSteps.Seat;
import io.github.cellul4r.max_flow_racer.support.LiveTestClient;
import io.github.cellul4r.max_flow_racer.support.LiveTestClient.Connection;
import io.github.cellul4r.max_flow_racer.support.PostgresContainerTest;
import io.github.cellul4r.max_flow_racer.support.TestAccounts;

/**
 * LS-6a against the real server: who may open a live connection at
 * /api/live, and which game channels they may listen to. A refusal is an
 * ERROR frame, after which the server closes the connection.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT,
        properties = "max-flow-racer.development-host.enabled=true")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class LiveAccessIntegrationTest extends PostgresContainerTest {
    private static final String NOT_IN_GAME = "You're not in this game. Enter the game PIN to join.";
    private static final String LOG_IN_FIRST = "Please log in first.";
    private static final String NOT_YOUR_CHANNEL = "You can't listen to that game.";

    @LocalServerPort
    private int port;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private SimpMessagingTemplate broker;

    private LiveTestClient live;
    private LiveGameSteps steps;

    @BeforeEach
    void setUp() {
        live = new LiveTestClient(port, broker);
        steps = new LiveGameSteps(mvc, jdbc);
    }

    @Test
    void aSeatedPlayerHearsTheirGame() throws Exception {
        Game game = steps.launch(1);
        Seat alex = steps.join(game, "Alex");

        Connection connection = live.asPlayer(alex.cookie());

        assertTrue(connection.isOpen());
        connection.listen(LiveTopics.game(game.id()));
        connection.disconnect();
    }

    @Test
    void theHostHearsBothChannelsOfTheirGame() throws Exception {
        Game game = steps.launch(1);

        Connection connection = live.asHost(game.host());

        connection.listen(LiveTopics.game(game.id()));
        connection.listen(LiveTopics.host(game.id()));
        connection.disconnect();
    }

    @Test
    void nobodyWithoutACookieOrAnOwnerIsLetIn() throws Exception {
        Connection connection = live.connect(new WebSocketHttpHeaders(), new StompHeaders());

        assertRefused(connection, NOT_IN_GAME);
    }

    @Test
    void anUnknownSeatCookieIsRefused() throws Exception {
        assertRefused(live.asPlayer("A".repeat(43)), NOT_IN_GAME);
    }

    @Test
    void aRemovedPlayerCannotListenAgain() throws Exception {
        Game game = steps.launch(1);
        Seat cy = steps.join(game, "Cy");
        steps.remove(game, cy).andExpect(status().isNoContent());

        assertRefused(live.asPlayer(cy.cookie()), NOT_IN_GAME);
    }

    /** LS-7e: the live connection follows the same hour as the player's HTTP reads. */
    @Test
    void aPlayerCannotListenAgainAnHourAfterTheGameEnds() throws Exception {
        Game game = steps.launch(1);
        Seat alex = steps.join(game, "Alex");
        steps.startRound(game, 1).andExpect(status().isOk());
        steps.endRound(game, 1).andExpect(status().isOk());
        Connection justAfter = live.asPlayer(alex.cookie());
        assertTrue(justAfter.isOpen());
        justAfter.disconnect();

        steps.moveFinishedGameIntoThePast(game, 61);

        assertRefused(live.asPlayer(alex.cookie()), NOT_IN_GAME);
    }

    @Test
    void anOwnerHeaderThatIsNotANumberIsRefused() throws Exception {
        assertRefused(live.asHost("abc"), LOG_IN_FIRST);
    }

    /** The frontend sends its number until the login pages exist, also for someone who logged in. */
    @Test
    void aRealLoginComesBeforeTheDevelopmentHost() throws Exception {
        String email = "real-" + UUID.randomUUID() + "@school.com";
        var browser = new Browser(mvc);
        browser.register(email, "blue-river7");
        browser.logIn(email, "blue-river7");
        Game game = steps.launchBy(TestAccounts.withEmail(jdbc, email), 1);
        StompHeaders connect = LiveTestClient.saying("host");
        connect.add("X-Owner-Id", String.valueOf(TestAccounts.newHost(jdbc)));

        Connection connection = live.connect(LiveTestClient.withCookies(browser.loginCookie()), connect);

        connection.listen(LiveTopics.host(game.id()));
        connection.disconnect();
    }

    @Test
    void aPlayerCannotListenToTheHostsChannel() throws Exception {
        Game game = steps.launch(1);
        Connection connection = live.asPlayer(steps.join(game, "Alex").cookie());

        connection.subscribe(LiveTopics.host(game.id()));

        assertEquals(NOT_YOUR_CHANNEL, connection.nextError());
        connection.awaitClosed();
    }

    @Test
    void aPlayerCannotListenToAnotherGame() throws Exception {
        Game game = steps.launch(1);
        Game other = steps.launch(1);
        Connection connection = live.asPlayer(steps.join(game, "Alex").cookie());

        connection.subscribe(LiveTopics.game(other.id()));

        assertEquals(NOT_YOUR_CHANNEL, connection.nextError());
        connection.awaitClosed();
    }

    @Test
    void anotherHostCannotListenToThisGame() throws Exception {
        Game game = steps.launch(1);
        Game theirs = steps.launch(1);
        Connection connection = live.asHost(theirs.host());

        connection.subscribe(LiveTopics.game(game.id()));

        assertEquals(NOT_YOUR_CHANNEL, connection.nextError());
        connection.awaitClosed();
    }

    @Test
    void anyOtherDestinationIsRefused() throws Exception {
        Game game = steps.launch(1);
        Connection connection = live.asHost(game.host());

        connection.subscribe("/topic/everything");

        assertEquals(NOT_YOUR_CHANNEL, connection.nextError());
        connection.awaitClosed();
    }

    @Test
    void browsersCannotSendMessages() throws Exception {
        Game game = steps.launch(1);
        Connection connection = live.asHost(game.host());

        connection.send(LiveTopics.game(game.id()), "{\"type\":\"FAKE\"}");

        assertEquals("Live updates only go from the server to you.", connection.nextError());
        connection.awaitClosed();
    }

    @Test
    void anotherSitesPageCannotOpenALiveConnection() throws Exception {
        Game game = steps.launch(1);
        WebSocketHttpHeaders handshake = new WebSocketHttpHeaders();
        handshake.setOrigin("https://evil.example");
        StompHeaders connect = LiveTestClient.saying("host");
        connect.add("X-Owner-Id", String.valueOf(game.host()));

        assertFalse(live.connect(handshake, connect).isOpen());
    }

    // --- helpers ---

    private static void assertRefused(Connection connection, String message) throws Exception {
        assertFalse(connection.isOpen());
        assertEquals(message, connection.nextError());
    }
}
