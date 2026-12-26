package io.github.cellul4r.max_flow_racer.livesession.presentation.live;

import static io.github.cellul4r.max_flow_racer.support.LiveTestClient.awaitEvent;
import static io.github.cellul4r.max_flow_racer.support.LiveTestClient.eventsUntil;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
 * LS-6d against the real server: two players race a Guided round over HTTP,
 * and after each verified finish the host's live board changes (FR-081); a
 * reloaded host page reads the same board, players never hear it, and the
 * last finish ends the round as ALL_FINISHED (FR-044).
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT,
        properties = "max-flow-racer.development-host.enabled=true")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class LiveScoreboardIntegrationTest extends PostgresContainerTest {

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
    void eachFinishChangesTheHostsBoardAndTheLastOneEndsTheRound() throws Exception {
        Game game = steps.launch(1);
        Seat alex = steps.join(game, "Alex");
        Seat bo = steps.join(game, "Bo");
        Connection host = live.asHost(game.host());
        BlockingQueue<String> hostBoard = host.listen(LiveTopics.host(game.id()));
        BlockingQueue<String> hostGame = host.listen(LiveTopics.game(game.id()));
        Connection alexTab = live.asPlayer(alex.cookie());
        BlockingQueue<String> alexHears = alexTab.listen(LiveTopics.game(game.id()));
        steps.startRound(game, 1).andExpect(status().isOk());
        steps.skipTheCountdown(game, 1);

        solver.finish(seat(alex), 1);

        String first = awaitEvent(hostBoard, "SCOREBOARD_CHANGED");
        assertEquals(List.of(alex.playerId(), bo.playerId()), ids(first, "$.data.rows[*].playerId"));
        assertEquals(List.of("FINISHED", "RACING"), JsonPath.read(first, "$.data.rows[*].status"));
        Map<String, Object> reloaded = JsonPath.read(LiveGameSteps.body(steps.scoreboard(game, 1)
                .andExpect(status().isOk()).andReturn()), "$");
        assertEquals(JsonPath.read(first, "$.data"), reloaded, "a reloaded page reads the board it heard");

        solver.finish(seat(bo), 1);

        String second = awaitEvent(hostBoard, "SCOREBOARD_CHANGED");
        assertEquals(List.of("FINISHED", "FINISHED"), JsonPath.read(second, "$.data.rows[*].status"));
        assertEquals("ALL_FINISHED", JsonPath.read(awaitEvent(hostGame, "ROUND_ENDED"), "$.data.endReason"));
        List<String> heardByAlex = eventsUntil(alexHears, "ROUND_ENDED");
        assertFalse(heardByAlex.stream().anyMatch(event -> event.contains("SCOREBOARD_CHANGED")),
                "players see the ranking when the round ends, not live");
        host.disconnect();
        alexTab.disconnect();
    }

    @Test
    void aWrongAnswerShowsOnTheHostsBoardAndThePlayerGoesOnRacing() throws Exception {
        Game game = steps.launch(1);
        Seat alex = steps.join(game, "Alex");
        steps.join(game, "Bo");
        Connection host = live.asHost(game.host());
        BlockingQueue<String> hostBoard = host.listen(LiveTopics.host(game.id()));
        steps.startRound(game, 1).andExpect(status().isOk());
        steps.skipTheCountdown(game, 1);

        ReferencePlayer.Solved run = solver.playEveryMove(seat(alex), 1);
        solver.finalAnswer(seat(alex), 1, ReferencePlayer.answerBody(run.position(), run.maxFlow() + 1, run))
                .andExpect(status().isOk());

        String board = awaitEvent(hostBoard, "SCOREBOARD_CHANGED");
        assertEquals(List.of("RACING", "RACING"), JsonPath.read(board, "$.data.rows[*].status"));
        assertEquals(List.of(1, 0), JsonPath.read(board, "$.data.rows[*].wrongFinalAnswers"));
        host.disconnect();
    }

    private static Cookie seat(Seat seat) {
        return new Cookie("mfr_seat", seat.cookie());
    }

    private static List<Long> ids(String event, String path) {
        List<Number> values = JsonPath.read(event, path);
        return values.stream().map(Number::longValue).toList();
    }
}
