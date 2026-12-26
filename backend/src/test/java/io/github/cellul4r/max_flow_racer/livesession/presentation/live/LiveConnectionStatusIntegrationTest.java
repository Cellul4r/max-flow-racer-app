package io.github.cellul4r.max_flow_racer.livesession.presentation.live;

import static io.github.cellul4r.max_flow_racer.support.LiveTestClient.awaitEvent;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
 * LS-6e against the real server: the host hears a player's first connection
 * open and their last one close, and the host's player list says who is
 * connected (FR-095, FR-097). Players never hear it (owner, 2026-12-21).
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT,
        properties = "max-flow-racer.development-host.enabled=true")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class LiveConnectionStatusIntegrationTest extends PostgresContainerTest {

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
    void theHostSeesPlayersComeAndGo() throws Exception {
        Game game = steps.launch(1);
        Seat alex = steps.join(game, "Alex");
        Seat bo = steps.join(game, "Bo");
        Seat cy = steps.join(game, "Cy");
        Connection host = live.asHost(game.host());
        BlockingQueue<String> hostHears = host.listen(LiveTopics.host(game.id()));
        Connection boTab = live.asPlayer(bo.cookie());
        BlockingQueue<String> boHears = boTab.listen(LiveTopics.game(game.id()));
        assertConnection(awaitEvent(hostHears, "PLAYER_CONNECTION"), bo, true);

        Connection alexTab = live.asPlayer(alex.cookie());
        assertConnection(awaitEvent(hostHears, "PLAYER_CONNECTION"), alex, true);
        assertEquals(List.of(true, true, false), connectedInList(game));

        Connection alexSecondTab = live.asPlayer(alex.cookie());
        alexSecondTab.listen(LiveTopics.game(game.id()));
        alexSecondTab.disconnect();
        alexTab.disconnect();

        // The second tab and the first close were silent: the next word about Alex is that they left.
        assertConnection(awaitEvent(hostHears, "PLAYER_CONNECTION"), alex, false);
        assertEquals(List.of(false, true, false), connectedInList(game));
        assertTrue(boHears.stream().noneMatch(event -> event.contains("PLAYER_CONNECTION")),
                "Players never hear who is connected");
        assertEquals(cy.playerId(), number(steps.players(game).andReturn().getResponse().getContentAsString(),
                "$[2].playerId"));
        host.disconnect();
        boTab.disconnect();
    }

    private List<Boolean> connectedInList(Game game) throws Exception {
        String players = steps.players(game).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(players, "$[*].connected");
    }

    private static void assertConnection(String event, Seat player, boolean connected) {
        assertEquals(player.playerId(), number(event, "$.data.playerId"));
        assertEquals(connected, JsonPath.read(event, "$.data.connected"));
    }

    private static long number(String json, String path) {
        Number value = JsonPath.read(json, path);
        return value.longValue();
    }
}
