package io.github.cellul4r.max_flow_racer.livesession.presentation.live;

import static io.github.cellul4r.max_flow_racer.support.LiveTestClient.awaitEvent;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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

import io.github.cellul4r.max_flow_racer.livesession.application.round.CloseDueRoundsUseCase;
import io.github.cellul4r.max_flow_racer.support.LiveGameSteps;
import io.github.cellul4r.max_flow_racer.support.LiveGameSteps.Game;
import io.github.cellul4r.max_flow_racer.support.LiveGameSteps.Seat;
import io.github.cellul4r.max_flow_racer.support.LiveTestClient;
import io.github.cellul4r.max_flow_racer.support.LiveTestClient.Connection;
import io.github.cellul4r.max_flow_racer.support.PostgresContainerTest;

import jakarta.servlet.http.Cookie;

/**
 * LS-6c against the real server: the host and the players hear a round's
 * countdown start with its times (FR-038, FR-039), its end with its results
 * however it ended (FR-043, FR-048), and the game finish after its last
 * round with the final results (FR-047). The deadline job is off in tests,
 * so the TIME_UP case runs one of its ticks by hand.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT,
        properties = "max-flow-racer.development-host.enabled=true")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class LiveRoundEventsIntegrationTest extends PostgresContainerTest {

    @LocalServerPort
    private int port;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private SimpMessagingTemplate broker;

    @Autowired
    private CloseDueRoundsUseCase deadlineJobTick;

    private LiveTestClient live;
    private LiveGameSteps steps;

    @BeforeEach
    void setUp() {
        live = new LiveTestClient(port, broker);
        steps = new LiveGameSteps(mvc, jdbc);
    }

    @Test
    void everyoneHearsTheCountdownWithTheTimesTheHostSees() throws Exception {
        Game game = steps.launch(2);
        Seat alex = steps.join(game, "Alex");
        Connection host = live.asHost(game.host());
        BlockingQueue<String> hostHears = host.listen(LiveTopics.game(game.id()));
        Connection alexTab = live.asPlayer(alex.cookie());
        BlockingQueue<String> alexHears = alexTab.listen(LiveTopics.game(game.id()));

        String started = LiveGameSteps.body(steps.startRound(game, 1).andExpect(status().isOk()).andReturn());

        String countdown = awaitEvent(hostHears, "COUNTDOWN_STARTED");
        assertEquals(countdown, awaitEvent(alexHears, "COUNTDOWN_STARTED"), "everyone hears the same event");
        assertEquals(1, (int) JsonPath.read(countdown, "$.data.roundNumber"));
        assertEquals("COUNTDOWN", JsonPath.read(countdown, "$.data.state"));
        for (String time : List.of("countdownStartedAt", "startedAt", "deadlineAt")) {
            assertEquals((String) JsonPath.read(started, "$.rounds[0]." + time),
                    JsonPath.read(countdown, "$.data." + time), time);
        }
        host.disconnect();
        alexTab.disconnect();
    }

    /** The host's "Start now": the phones hear the new start at once, and the round's network opens for its players. */
    @Test
    void skippingTheCountdownStartsTheRoundForEveryone() throws Exception {
        Game game = steps.launch(2);
        Seat alex = steps.join(game, "Alex");
        Connection alexTab = live.asPlayer(alex.cookie());
        BlockingQueue<String> alexHears = alexTab.listen(LiveTopics.game(game.id()));
        steps.startRound(game, 1).andExpect(status().isOk());
        Cookie alexCookie = new Cookie("mfr_seat", alex.cookie());
        mvc.perform(get("/api/seats/me/rounds/1/attempt").cookie(alexCookie)).andExpect(status().isConflict());

        String started = LiveGameSteps.body(steps.skipCountdown(game, 1).andExpect(status().isOk()).andReturn());

        String skipped = awaitEvent(alexHears, "COUNTDOWN_SKIPPED");
        assertEquals("ACTIVE", JsonPath.read(skipped, "$.data.state"));
        for (String time : List.of("countdownStartedAt", "startedAt", "deadlineAt")) {
            assertEquals((String) JsonPath.read(started, "$.rounds[0]." + time),
                    JsonPath.read(skipped, "$.data." + time), time);
        }
        mvc.perform(get("/api/seats/me/rounds/1/attempt").cookie(alexCookie)).andExpect(status().isOk());
        alexTab.disconnect();
    }

    @Test
    void theHostsEndIsHeardWithTheRoundsResults() throws Exception {
        Game game = steps.launch(2);
        Seat alex = steps.join(game, "Alex");
        Connection alexTab = live.asPlayer(alex.cookie());
        BlockingQueue<String> alexHears = alexTab.listen(LiveTopics.game(game.id()));
        steps.startRound(game, 1).andExpect(status().isOk());

        steps.endRound(game, 1).andExpect(status().isOk());

        String ended = awaitEvent(alexHears, "ROUND_ENDED");
        assertEquals(1, (int) JsonPath.read(ended, "$.data.roundNumber"));
        assertEquals("HOST", JsonPath.read(ended, "$.data.endReason"));
        assertEquals(List.of("Alex"), JsonPath.read(ended, "$.data.rows[*].nickname"));
        Map<String, Object> results = JsonPath.read(ended, "$.data");
        assertNull(results.get("myPlayerId"), "the same results for everyone, so no one is singled out");
        assertEquals(alex.playerId(), ((Number) JsonPath.read(ended, "$.data.rows[0].playerId")).longValue());
        alexTab.disconnect();
    }

    @Test
    void theLastRoundRunningOutOfTimeIsHeardThenTheFinalResults() throws Exception {
        Game game = steps.launch(1);
        Seat alex = steps.join(game, "Alex");
        Connection host = live.asHost(game.host());
        BlockingQueue<String> hostHears = host.listen(LiveTopics.game(game.id()));
        steps.startRound(game, 1).andExpect(status().isOk());
        awaitEvent(hostHears, "COUNTDOWN_STARTED");
        steps.moveRoundIntoThePast(game, 1);
        steps.moveLaunchIntoThePast(game);

        deadlineJobTick.execute();

        String ended = awaitEvent(hostHears, "ROUND_ENDED");
        assertEquals("TIME_UP", JsonPath.read(ended, "$.data.endReason"));
        String finished = awaitEvent(hostHears, "GAME_FINISHED");
        assertEquals("FINISHED", JsonPath.read(finished, "$.data.state"));
        assertEquals(List.of(1), JsonPath.read(finished, "$.data.endedRounds"));
        assertEquals(alex.playerId(), ((Number) JsonPath.read(finished, "$.data.standings[0].playerId")).longValue());
        host.disconnect();
    }
}
