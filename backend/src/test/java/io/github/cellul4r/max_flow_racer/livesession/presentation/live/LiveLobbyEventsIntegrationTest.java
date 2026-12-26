package io.github.cellul4r.max_flow_racer.livesession.presentation.live;

import static io.github.cellul4r.max_flow_racer.support.LiveTestClient.awaitEvent;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.concurrent.BlockingQueue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;

import io.github.cellul4r.max_flow_racer.support.LiveGameSteps;
import io.github.cellul4r.max_flow_racer.support.LiveGameSteps.Game;
import io.github.cellul4r.max_flow_racer.support.LiveGameSteps.Seat;
import io.github.cellul4r.max_flow_racer.support.LiveTestClient;
import io.github.cellul4r.max_flow_racer.support.LiveTestClient.Connection;
import io.github.cellul4r.max_flow_racer.support.PostgresContainerTest;

/**
 * LS-6b against the real server: the lobby hears players join, change their
 * avatar, get removed, and leave (FR-033, FR-034, FR-094, FR-113), and the
 * connections of a player who is out are told and then closed.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT,
        properties = "max-flow-racer.development-host.enabled=true")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class LiveLobbyEventsIntegrationTest extends PostgresContainerTest {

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
    void theHostHearsAPlayerJoinAndChangeTheirAvatar() throws Exception {
        Game game = steps.launch(1);
        Connection host = live.asHost(game.host());
        BlockingQueue<String> lobby = host.listen(LiveTopics.game(game.id()));
        Instant before = Instant.now().truncatedTo(ChronoUnit.SECONDS);

        Seat bo = steps.join(game, "Bo");

        String joined = awaitEvent(lobby, "PLAYER_JOINED");
        assertEquals(game.id(), number(joined, "$.gameId"));
        assertEquals(bo.playerId(), number(joined, "$.data.playerId"));
        assertEquals("Bo", JsonPath.read(joined, "$.data.nickname"));
        assertFalse(Instant.parse(JsonPath.read(joined, "$.serverTime")).isBefore(before));

        steps.changeAvatar(bo, "HEXAGON").andExpect(status().isOk());

        String changed = awaitEvent(lobby, "AVATAR_CHANGED");
        assertEquals(bo.playerId(), number(changed, "$.data.playerId"));
        assertEquals("HEXAGON", JsonPath.read(changed, "$.data.avatar"));
        host.disconnect();
    }

    @Test
    void aRemovalIsHeardByEveryoneAndTheRemovedPlayerIsDisconnected() throws Exception {
        Game game = steps.launch(1);
        Seat alex = steps.join(game, "Alex");
        Seat cy = steps.join(game, "Cy");
        Connection host = live.asHost(game.host());
        BlockingQueue<String> hostHears = host.listen(LiveTopics.game(game.id()));
        Connection alexTab = live.asPlayer(alex.cookie());
        BlockingQueue<String> alexHears = alexTab.listen(LiveTopics.game(game.id()));
        Connection cyTab = live.asPlayer(cy.cookie());
        cyTab.listen(LiveTopics.game(game.id()));

        steps.remove(game, cy).andExpect(status().isNoContent());

        assertEquals(cy.playerId(), number(awaitEvent(hostHears, "PLAYER_REMOVED"), "$.data.playerId"));
        assertEquals(cy.playerId(), number(awaitEvent(alexHears, "PLAYER_REMOVED"), "$.data.playerId"));
        assertEquals("You were removed from this game.", cyTab.nextError());
        cyTab.awaitClosed();
        host.disconnect();
        alexTab.disconnect();
    }

    /** FR-113, in a full game: both of the player's tabs are told, and someone else gets the place and the name. */
    @Test
    void aPlayerWhoLeavesFreesTheirPlaceAndBothTheirTabsAreTold() throws Exception {
        Game game = steps.launch(1);
        Seat alex = steps.join(game, "Alex");
        for (int other = 2; other <= 25; other++) {
            steps.join(game, "Player " + other);
        }
        Connection host = live.asHost(game.host());
        BlockingQueue<String> hostHears = host.listen(LiveTopics.game(game.id()));
        Connection phone = live.asPlayer(alex.cookie());
        phone.listen(LiveTopics.game(game.id()));
        Connection otherTab = live.asPlayer(alex.cookie());
        otherTab.listen(LiveTopics.game(game.id()));

        steps.leave(alex).andExpect(status().isNoContent());

        assertEquals(alex.playerId(), number(awaitEvent(hostHears, "PLAYER_REMOVED"), "$.data.playerId"));
        for (Connection tab : List.of(phone, otherTab)) {
            assertEquals("You left this game.", tab.nextError());
            tab.awaitClosed();
        }
        steps.playerView(alex).andExpect(status().isUnauthorized());
        steps.leave(alex).andExpect(status().isNoContent());

        Seat newcomer = steps.join(game, "Alex");
        assertEquals(newcomer.playerId(), number(awaitEvent(hostHears, "PLAYER_JOINED"), "$.data.playerId"));
        host.disconnect();
    }

    @Test
    void aPlayerInAStartedGameCannotLeaveAndKeepsTheirSeat() throws Exception {
        Game game = steps.launch(1);
        Seat alex = steps.join(game, "Alex");
        steps.startRound(game, 1).andExpect(status().isOk());

        steps.leave(alex).andExpect(status().isConflict());

        steps.playerView(alex).andExpect(status().isOk());
    }

    @Test
    void joiningAnotherGameIsHeardInTheOldLobbyAndTheNewOne() throws Exception {
        Game oldGame = steps.launch(1);
        Game newGame = steps.launch(1);
        Seat old = steps.join(oldGame, "Alex");
        Connection oldHost = live.asHost(oldGame.host());
        BlockingQueue<String> oldLobby = oldHost.listen(LiveTopics.game(oldGame.id()));
        Connection newHost = live.asHost(newGame.host());
        BlockingQueue<String> newLobby = newHost.listen(LiveTopics.game(newGame.id()));

        Seat current = steps.joinFromTheSameBrowser(newGame, "Alex", old);

        assertEquals(current.playerId(), number(awaitEvent(newLobby, "PLAYER_JOINED"), "$.data.playerId"));
        String left = awaitEvent(oldLobby, "PLAYER_REMOVED");
        assertEquals(oldGame.id(), number(left, "$.gameId"));
        assertEquals(old.playerId(), number(left, "$.data.playerId"));
        oldHost.disconnect();
        newHost.disconnect();
    }

    private static long number(String event, String path) {
        Number value = JsonPath.read(event, path);
        return value.longValue();
    }
}
