package io.github.cellul4r.max_flow_racer.livesession.presentation.live;

import static io.github.cellul4r.max_flow_racer.support.LiveTestClient.awaitEvent;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.HashMap;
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

import io.github.cellul4r.max_flow_racer.problem.domain.generation.reference.ReferenceAugmentation;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.reference.ReferenceFlowAnalyzer;
import io.github.cellul4r.max_flow_racer.support.LiveGameSteps;
import io.github.cellul4r.max_flow_racer.support.LiveGameSteps.Game;
import io.github.cellul4r.max_flow_racer.support.LiveGameSteps.Seat;
import io.github.cellul4r.max_flow_racer.support.LiveTestClient;
import io.github.cellul4r.max_flow_racer.support.LiveTestClient.Connection;
import io.github.cellul4r.max_flow_racer.support.PostgresContainerTest;
import io.github.cellul4r.max_flow_racer.support.ReferencePlayer;
import io.github.cellul4r.max_flow_racer.support.ReferencePlayer.Position;
import io.github.cellul4r.max_flow_racer.support.ReferencePlayer.Residual;
import jakarta.servlet.http.Cookie;

/**
 * LS-7e against the real server: a player who drops out during a round comes
 * back with the same cookie to the same seat and the exact position they had
 * saved, and a round that ended meanwhile stays ended.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT,
        properties = "max-flow-racer.development-host.enabled=true")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class LivePlayerReconnectIntegrationTest extends PostgresContainerTest {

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
    private ReferencePlayer browser;

    @BeforeEach
    void setUp() {
        live = new LiveTestClient(port, broker);
        steps = new LiveGameSteps(mvc, jdbc);
        browser = new ReferencePlayer(mvc);
    }

    /**
     * FR-102, FR-103, FR-110: the round goes on for everyone else, and the
     * player's saved move comes back as they typed it, wrong value included.
     */
    @Test
    void aPlayerWhoDropsOutMidRoundGetsTheirSeatAndExactPositionBack() throws Exception {
        Game game = steps.launchChallenge(1);
        Seat alex = steps.join(game, "Alex");
        Seat bo = steps.join(game, "Bo");
        Connection host = live.asHost(game.host());
        BlockingQueue<String> hostHears = host.listen(LiveTopics.host(game.id()));
        Connection alexTab = connectedPlayer(game, alex, hostHears);
        openRound(game);
        List<ReferenceAugmentation> solution = solution(alex);
        assertTrue(solution.size() >= 2, "the round needs a second move to play after coming back");
        Position wrong = playWithAWrongValue(alex, solution.get(0));
        String before = attempt(alex);
        String roundBefore = roundOne(alex);

        dropOut(alexTab, alex, hostHears);
        play(bo, solution.get(0));
        assertEquals(roundBefore, roundOne(bo), "the round keeps its times and state");

        Connection back = connectedPlayer(game, alex, hostHears);
        assertEquals(alex.playerId(), number(lobby(alex), "$.me.playerId"));
        assertEquals(before, attempt(alex), "the exact position, wrong value included");
        Position next = play(alex, solution.get(1));
        assertEquals(wrong.revision() + 1, next.revision());

        back.disconnect();
        host.disconnect();
    }

    /** FR-112: coming back late shows the last saved position, and nothing sent late changes the round. */
    @Test
    void aRoundThatEndedWhileAPlayerWasAwayStaysEnded() throws Exception {
        Game game = steps.launchChallenge(2);
        Seat alex = steps.join(game, "Alex");
        Connection host = live.asHost(game.host());
        BlockingQueue<String> hostHears = host.listen(LiveTopics.host(game.id()));
        Connection alexTab = connectedPlayer(game, alex, hostHears);
        openRound(game);
        List<ReferenceAugmentation> solution = solution(alex);
        Position saved = playWithAWrongValue(alex, solution.get(0));

        dropOut(alexTab, alex, hostHears);
        steps.endRound(game, 1).andExpect(status().isOk());
        String endedRound = roundOne(alex);
        String results = results(game);
        assertEquals("ENDED", JsonPath.read(lobby(alex), "$.rounds[0].state"));

        Connection back = connectedPlayer(game, alex, hostHears);
        Position position = Position.of(attempt(alex));
        assertEquals(saved.head(), position.head());
        assertEquals(saved.snapshot(), position.snapshot());
        browser.move(cookie(alex), 1, position,
                        ReferencePlayer.moveJson(solution.get(1), solution.get(1).bottleneck(), position.snapshot()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("This round has ended."));

        assertEquals(position, Position.of(attempt(alex)));
        assertEquals(endedRound, roundOne(alex));
        assertEquals(results, results(game));
        back.disconnect();
        host.disconnect();
    }

    // --- playing ---

    private void openRound(Game game) throws Exception {
        steps.startRound(game, 1).andExpect(status().isOk());
        steps.skipTheCountdown(game, 1);
    }

    private List<ReferenceAugmentation> solution(Seat seat) throws Exception {
        return new ReferenceFlowAnalyzer().analyze(ReferencePlayer.networkOf(attempt(seat))).augmentations();
    }

    private Position play(Seat seat, ReferenceAugmentation step) throws Exception {
        Position from = Position.of(attempt(seat));
        return send(seat, from, ReferencePlayer.moveJson(step, step.bottleneck(), from.snapshot()));
    }

    /** Plays the step but leaves one unit too many on its first edge, which Challenge Mode saves as typed. */
    private Position playWithAWrongValue(Seat seat, ReferenceAugmentation step) throws Exception {
        Position from = Position.of(attempt(seat));
        Residual first = Residual.of(step.path().get(0));
        Map<Residual, Integer> misread = new HashMap<>(from.snapshot());
        misread.merge(first, 1, Integer::sum);
        Position saved = send(seat, from, ReferencePlayer.moveJson(step, step.bottleneck(), misread));
        assertEquals(from.snapshot().get(first) - step.bottleneck() + 1, saved.snapshot().get(first));
        return saved;
    }

    private Position send(Seat seat, Position from, String move) throws Exception {
        return Position.of(browser.move(cookie(seat), 1, from, move)
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }

    // --- connecting ---

    /** Opens the player's live connection and waits until the host has heard of it. */
    private Connection connectedPlayer(Game game, Seat seat, BlockingQueue<String> hostHears) throws Exception {
        Connection connection = live.asPlayer(seat.cookie());
        assertTrue(connection.isOpen());
        connection.listen(LiveTopics.game(game.id()));
        assertConnection(awaitEvent(hostHears, "PLAYER_CONNECTION"), seat, true);
        return connection;
    }

    private static void dropOut(Connection connection, Seat seat, BlockingQueue<String> hostHears) throws Exception {
        connection.disconnect();
        assertConnection(awaitEvent(hostHears, "PLAYER_CONNECTION"), seat, false);
    }

    private static void assertConnection(String event, Seat seat, boolean connected) {
        assertEquals(seat.playerId(), number(event, "$.data.playerId"));
        assertEquals(connected, JsonPath.<Boolean>read(event, "$.data.connected"));
    }

    // --- reading ---

    private String attempt(Seat seat) throws Exception {
        return browser.attempt(cookie(seat), 1).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    private String lobby(Seat seat) throws Exception {
        return mvc.perform(get("/api/seats/me").cookie(cookie(seat))).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    /** Round 1 with its state, times, and end, as the player sees it. */
    private String roundOne(Seat seat) throws Exception {
        return JsonPath.read(lobby(seat), "$.rounds[0]").toString();
    }

    private String results(Game game) throws Exception {
        return steps.results(game).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private static Cookie cookie(Seat seat) {
        return new Cookie("mfr_seat", seat.cookie());
    }

    private static long number(String json, String path) {
        Number value = JsonPath.read(json, path);
        return value.longValue();
    }
}
