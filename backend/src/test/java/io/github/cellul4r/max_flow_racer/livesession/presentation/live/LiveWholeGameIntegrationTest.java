package io.github.cellul4r.max_flow_racer.livesession.presentation.live;

import static io.github.cellul4r.max_flow_racer.support.LiveTestClient.awaitEvent;
import static io.github.cellul4r.max_flow_racer.support.LiveTestClient.eventsUntil;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;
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
import io.github.cellul4r.max_flow_racer.support.ReferencePlayer;
import jakarta.servlet.http.Cookie;

/**
 * LS-6f against the real server: one whole two-round game while a host and
 * two players listen. The players join and connect, race round 1 until
 * everyone has finished, and the host ends round 2, which finishes the game
 * (FR-033, FR-038, FR-039, FR-044, FR-047, FR-081, FR-095). Players hear
 * the same events in the same order and never the host's own.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT,
        properties = "max-flow-racer.development-host.enabled=true")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class LiveWholeGameIntegrationTest extends PostgresContainerTest {

    private static final List<String> HOST_ONLY = List.of("SCOREBOARD_CHANGED", "PLAYER_CONNECTION");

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
    private ReferencePlayer solver;

    @BeforeEach
    void setUp() {
        live = new LiveTestClient(port, broker);
        steps = new LiveGameSteps(mvc, jdbc);
        solver = new ReferencePlayer(mvc);
    }

    @Test
    void aHostAndTwoPlayersHearAWholeGame() throws Exception {
        // The lobby: the host listens before anyone joins.
        Game game = steps.launch(2);
        Connection host = live.asHost(game.host());
        BlockingQueue<String> hostGame = host.listen(LiveTopics.game(game.id()));
        BlockingQueue<String> hostOnly = host.listen(LiveTopics.host(game.id()));
        Seat alex = steps.join(game, "Alex");
        Seat bo = steps.join(game, "Bo");
        assertEquals(alex.playerId(), number(awaitEvent(hostGame, "PLAYER_JOINED", "Alex"), "$.data.playerId"));
        assertEquals(bo.playerId(), number(awaitEvent(hostGame, "PLAYER_JOINED", "Bo"), "$.data.playerId"));
        Connection alexTab = live.asPlayer(alex.cookie());
        BlockingQueue<String> alexHears = alexTab.listen(LiveTopics.game(game.id()));
        assertConnection(awaitEvent(hostOnly, "PLAYER_CONNECTION"), alex, true);
        Connection boTab = live.asPlayer(bo.cookie());
        BlockingQueue<String> boHears = boTab.listen(LiveTopics.game(game.id()));
        assertConnection(awaitEvent(hostOnly, "PLAYER_CONNECTION"), bo, true);

        // Round 1: everyone hears the countdown, the host's board moves, the last finish ends it.
        steps.startRound(game, 1).andExpect(status().isOk());
        String countdown = awaitEvent(hostGame, "COUNTDOWN_STARTED");
        assertEquals(1, (int) JsonPath.read(countdown, "$.data.roundNumber"));
        steps.skipTheCountdown(game, 1);
        solver.finish(seat(alex), 1);
        assertEquals(List.of("FINISHED", "RACING"),
                JsonPath.read(awaitEvent(hostOnly, "SCOREBOARD_CHANGED"), "$.data.rows[*].status"));
        solver.finish(seat(bo), 1);
        assertEquals(List.of("FINISHED", "FINISHED"),
                JsonPath.read(awaitEvent(hostOnly, "SCOREBOARD_CHANGED"), "$.data.rows[*].status"));
        String firstEnd = awaitEvent(hostGame, "ROUND_ENDED");
        assertEquals("ALL_FINISHED", JsonPath.read(firstEnd, "$.data.endReason"));

        // Round 2: the host ends it, which finishes the game.
        steps.startRound(game, 2).andExpect(status().isOk());
        assertEquals(2, (int) JsonPath.read(awaitEvent(hostGame, "COUNTDOWN_STARTED"), "$.data.roundNumber"));
        steps.endRound(game, 2).andExpect(status().isOk());
        String secondEnd = awaitEvent(hostGame, "ROUND_ENDED");
        assertEquals(2, (int) JsonPath.read(secondEnd, "$.data.roundNumber"));
        assertEquals("HOST", JsonPath.read(secondEnd, "$.data.endReason"));
        String finished = awaitEvent(hostGame, "GAME_FINISHED");
        assertEquals("FINISHED", JsonPath.read(finished, "$.data.state"));
        assertEquals(List.of(1, 2), JsonPath.read(finished, "$.data.endedRounds"));
        Map<String, Object> reloaded = JsonPath.read(LiveGameSteps.body(steps.results(game)
                .andExpect(status().isOk()).andReturn()), "$");
        assertEquals(JsonPath.read(finished, "$.data"), reloaded, "a reloaded page reads the results it heard");

        // Who heard what: both players the same events, in order, and none of the host's own.
        List<String> heardByAlex = eventsUntil(alexHears, "GAME_FINISHED");
        List<String> heardByBo = eventsUntil(boHears, "GAME_FINISHED");
        assertEquals(List.of("COUNTDOWN_STARTED", "ROUND_ENDED", "COUNTDOWN_STARTED", "ROUND_ENDED", "GAME_FINISHED"),
                types(heardByAlex));
        assertEquals(heardByAlex, heardByBo, "every player hears the same events in the same order");
        assertTrue(heardByAlex.stream().noneMatch(event -> HOST_ONLY.stream().anyMatch(event::contains)),
                "players never hear the host's own events");
        assertEquals(List.of(countdown, firstEnd), heardByAlex.subList(0, 2), "players hear what the host hears");

        // Leaving: the host sees Bo go.
        boTab.disconnect();
        assertConnection(awaitEvent(hostOnly, "PLAYER_CONNECTION"), bo, false);
        alexTab.disconnect();
        host.disconnect();
    }

    private static Cookie seat(Seat seat) {
        return new Cookie("mfr_seat", seat.cookie());
    }

    private static List<String> types(List<String> events) {
        return events.stream().map(event -> (String) JsonPath.read(event, "$.type")).toList();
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
