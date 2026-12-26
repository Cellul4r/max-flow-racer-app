package io.github.cellul4r.max_flow_racer.livesession.presentation.live;

import static io.github.cellul4r.max_flow_racer.support.LiveTestClient.awaitEvent;
import static io.github.cellul4r.max_flow_racer.support.LiveTestClient.eventsUntil;
import static org.hamcrest.Matchers.contains;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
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
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;

import io.github.cellul4r.max_flow_racer.livesession.application.host.CloseAbandonedGamesUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.round.CloseDueRoundsUseCase;
import io.github.cellul4r.max_flow_racer.support.LiveGameSteps;
import io.github.cellul4r.max_flow_racer.support.LiveGameSteps.Game;
import io.github.cellul4r.max_flow_racer.support.LiveGameSteps.Seat;
import io.github.cellul4r.max_flow_racer.support.LiveTestClient;
import io.github.cellul4r.max_flow_racer.support.LiveTestClient.Connection;
import io.github.cellul4r.max_flow_racer.support.PostgresContainerTest;
import io.github.cellul4r.max_flow_racer.support.ReferencePlayer;
import jakarta.servlet.http.Cookie;

/**
 * LS-7f: the two stories of a host who drops out during a round, from start
 * to end against the real server: they come back and go on, or they never do
 * and the game closes (FR-104 to FR-109). What players hear live, a page
 * opened late reads over HTTP. The background job is off in tests, so each
 * test runs its ticks itself and moves the stored times into the past.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT,
        properties = "max-flow-racer.development-host.enabled=true")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class LiveHostRecoveryIntegrationTest extends PostgresContainerTest {

    @LocalServerPort
    private int port;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private SimpMessagingTemplate broker;

    @Autowired
    private CloseDueRoundsUseCase closeDueRounds;

    @Autowired
    private CloseAbandonedGamesUseCase closeAbandonedGames;

    private LiveTestClient live;
    private LiveGameSteps steps;

    @BeforeEach
    void setUp() {
        live = new LiveTestClient(port, broker);
        steps = new LiveGameSteps(mvc, jdbc);
    }

    @Test
    void aHostWhoDropsOutMidRoundComesBackToTheSameGame() throws Exception {
        Game game = steps.launch(2);
        steps.moveLaunchIntoThePast(game);
        Seat alex = steps.join(game, "Alex");
        Connection alexTab = live.asPlayer(alex.cookie());
        BlockingQueue<String> alexHears = alexTab.listen(LiveTopics.game(game.id()));
        Connection host = watchingHost(game);
        steps.startRound(game, 1).andExpect(status().isOk());
        steps.skipTheCountdown(game, 1);
        Object round = field(steps.playerView(alex), "rounds", 0);

        host.disconnect();
        Instant left = awaitHostAway(game);
        assertEquals(left.plus(Duration.ofMinutes(7)), time(steps.hostView(game), "closesAt"));
        assertNull(time(steps.playerView(alex), "hostAwaySince"), "the grace stays silent for players");
        assertNull(time(steps.playerView(alex), "closesAt"));

        awayFor(game, "3 minutes");
        closeAbandonedGames.execute();
        Map<String, String> told = JsonPath.read(awaitEvent(alexHears, "\"HOST_AWAY\""), "$.data");
        assertEquals(Instant.parse(told.get("hostAwaySince")), time(steps.playerView(alex), "hostAwaySince"));
        assertEquals(Instant.parse(told.get("closesAt")), time(steps.playerView(alex), "closesAt"));
        assertEquals(round, field(steps.playerView(alex), "rounds", 0), "the round keeps its times (FR-104)");
        new ReferencePlayer(mvc).playEveryMove(new Cookie("mfr_seat", alex.cookie()), 1);

        Connection back = watchingHost(game);
        eventsUntil(alexHears, "\"HOST_BACK\"");
        assertNull(time(steps.playerView(alex), "hostAwaySince"));
        assertNull(time(steps.playerView(alex), "closesAt"));
        steps.endRound(game, 1).andExpect(status().isOk())
                .andExpect(jsonPath("$.hostAwaySince").isEmpty())
                .andExpect(jsonPath("$.endReason").isEmpty());
        steps.startRound(game, 2).andExpect(status().isOk()).andExpect(jsonPath("$.state").value("IN_ROUND"));
        back.disconnect();
        alexTab.disconnect();
    }

    @Test
    void aHostWhoNeverComesBackLosesTheGameOnlyAfterItsRoundEnds() throws Exception {
        Game game = steps.launch(3);
        steps.moveLaunchIntoThePast(game);
        Seat alex = steps.join(game, "Alex");
        Connection host = watchingHost(game);
        steps.startRound(game, 1).andExpect(status().isOk());
        steps.endRound(game, 1).andExpect(status().isOk());
        steps.startRound(game, 2).andExpect(status().isOk());
        host.disconnect();
        awaitHostAway(game);

        awayFor(game, "8 minutes");
        closeAbandonedGames.execute();
        for (ResultActions view : views(game, alex)) {
            view.andExpect(jsonPath("$.state").value("IN_ROUND"))
                    .andExpect(jsonPath("$.endReason").isEmpty());
            assertTrue(time(view, "closesAt").isBefore(Instant.now()), "past its time, but its round goes on");
        }

        steps.moveRoundIntoThePast(game, 2);
        closeDueRounds.execute();
        steps.playerView(alex).andExpect(jsonPath("$.state").value("BETWEEN_ROUNDS"))
                .andExpect(jsonPath("$.rounds[1].endReason").value("TIME_UP"))
                .andExpect(jsonPath("$.rounds[2].state").value("PENDING"));

        closeAbandonedGames.execute();
        for (ResultActions view : views(game, alex)) {
            view.andExpect(jsonPath("$.state").value("FINISHED"))
                    .andExpect(jsonPath("$.endReason").value("HOST_LEFT"))
                    .andExpect(jsonPath("$.hostAwaySince").isEmpty())
                    .andExpect(jsonPath("$.closesAt").isEmpty())
                    .andExpect(jsonPath("$.rounds[2].state").value("PENDING"));
        }
        steps.results(game).andExpect(status().isOk()).andExpect(jsonPath("$.endedRounds", contains(1, 2)));
        steps.startRound(game, 3).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("This game has finished."));
        mvc.perform(get("/api/join-codes/" + game.pin())).andExpect(status().isNotFound());
    }

    /** Opens the host's live page and waits until the server counts them as present. */
    private Connection watchingHost(Game game) throws Exception {
        Connection host = live.asHost(game.host());
        host.listen(LiveTopics.host(game.id()));
        awaitHost(game, false);
        return host;
    }

    private Instant awaitHostAway(Game game) throws Exception {
        awaitHost(game, true);
        Instant since = time(steps.hostView(game), "hostAwaySince");
        assertNotNull(since, "the host's own view shows the absence at once");
        return since;
    }

    private void awaitHost(Game game, boolean away) throws InterruptedException {
        long deadline = System.currentTimeMillis() + LiveTestClient.WAIT_SECONDS * 1000;
        while (System.currentTimeMillis() < deadline) {
            if (jdbc.queryForObject("SELECT host_disconnected_at IS NOT NULL FROM game_sessions WHERE id = ?",
                    Boolean.class, game.id()) == away) {
                return;
            }
            Thread.sleep(50);
        }
        throw new AssertionError("The host of game " + game.id() + " was never stored as away: " + away);
    }

    /** As if the host's last watcher had left this long ago. */
    private void awayFor(Game game, String interval) {
        jdbc.update("UPDATE game_sessions SET host_disconnected_at = now() - CAST(? AS INTERVAL) WHERE id = ?",
                interval, game.id());
    }

    private List<ResultActions> views(Game game, Seat seat) throws Exception {
        return List.of(steps.hostView(game).andExpect(status().isOk()),
                steps.playerView(seat).andExpect(status().isOk()));
    }

    /** A time in the view; null when the view has none. */
    private static Instant time(ResultActions view, String name) throws Exception {
        Map<String, Object> body = JsonPath.read(LiveGameSteps.body(view.andReturn()), "$");
        return body.get(name) == null ? null : Instant.parse((String) body.get(name));
    }

    private static Object field(ResultActions view, String list, int index) throws Exception {
        return JsonPath.read(LiveGameSteps.body(view.andReturn()), "$.%s[%d]".formatted(list, index));
    }
}
