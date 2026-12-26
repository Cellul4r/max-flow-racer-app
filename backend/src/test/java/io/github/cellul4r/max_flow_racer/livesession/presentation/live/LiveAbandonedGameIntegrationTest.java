package io.github.cellul4r.max_flow_racer.livesession.presentation.live;

import static io.github.cellul4r.max_flow_racer.support.LiveTestClient.eventsUntil;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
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
import org.springframework.messaging.simp.broker.SimpleBrokerMessageHandler;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import io.github.cellul4r.max_flow_racer.livesession.application.host.CloseAbandonedGamesUseCase;
import io.github.cellul4r.max_flow_racer.support.LiveGameSteps;
import io.github.cellul4r.max_flow_racer.support.LiveGameSteps.Game;
import io.github.cellul4r.max_flow_racer.support.LiveTestClient;
import io.github.cellul4r.max_flow_racer.support.LiveTestClient.Connection;
import io.github.cellul4r.max_flow_racer.support.PostgresContainerTest;

/**
 * LS-7d against the real server and database: players hear once that their
 * host is away, and then that the host is back or that the game closed
 * (FR-105 to FR-109). The background job is off in tests, so each test runs
 * its ticks itself and moves the stored times into the past.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT,
        properties = "max-flow-racer.development-host.enabled=true")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class LiveAbandonedGameIntegrationTest extends PostgresContainerTest {

    @LocalServerPort
    private int port;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private SimpMessagingTemplate broker;

    @Autowired
    private SimpleBrokerMessageHandler brokerHandler;

    @Autowired
    private CloseAbandonedGamesUseCase job;

    private LiveTestClient live;
    private LiveGameSteps steps;

    @BeforeEach
    void setUp() {
        live = new LiveTestClient(port, broker);
        steps = new LiveGameSteps(mvc, jdbc);
    }

    @Test
    void aGameWhoseHostNeverComesClosesWithItsStandingsAndFreesItsPin() throws Exception {
        Game game = steps.launch(2);
        steps.moveLaunchIntoThePast(game);
        Connection alex = live.asPlayer(steps.join(game, "Alex").cookie());
        BlockingQueue<String> alexHears = alex.listen(LiveTopics.game(game.id()));

        awayFor(game, "3 minutes");
        job.execute();
        job.execute();
        awayFor(game, "8 minutes");
        job.execute();

        List<String> heard = eventsUntil(alexHears, "GAME_CLOSED");
        assertEquals(2, heard.size(), "one HOST_AWAY, then GAME_CLOSED: " + heard);
        assertTrue(heard.getFirst().contains("\"HOST_AWAY\""), heard.getFirst());
        assertTrue(heard.getFirst().contains("\"hostAwaySince\"") && heard.getFirst().contains("\"closesAt\""),
                heard.getFirst());
        assertTrue(heard.getLast().contains("\"Alex\"") && heard.getLast().contains("\"FINISHED\""), heard.getLast());
        assertEquals(Map.of("state", "FINISHED", "end_reason", "HOST_LEFT"), jdbc.queryForMap(
                "SELECT state, end_reason FROM game_sessions WHERE id = ?", game.id()));
        mvc.perform(get("/api/join-codes/" + game.pin())).andExpect(status().isNotFound());
        steps.results(game).andExpect(status().isOk()).andExpect(jsonPath("$.state", is("FINISHED")));
        alex.disconnect();
    }

    @Test
    void aHostWhoReturnsDuringTheWaitIsAnnouncedAndKeepsTheirGame() throws Exception {
        Game game = steps.launch(1);
        steps.moveLaunchIntoThePast(game);
        Connection alex = live.asPlayer(steps.join(game, "Alex").cookie());
        BlockingQueue<String> alexHears = alex.listen(LiveTopics.game(game.id()));
        awayFor(game, "3 minutes");
        job.execute();

        Connection host = live.asHost(game.host());
        host.listen(LiveTopics.host(game.id()));

        List<String> heard = eventsUntil(alexHears, "HOST_BACK");
        assertEquals(2, heard.size(), "HOST_AWAY, then HOST_BACK: " + heard);
        assertTrue(heard.getFirst().contains("\"HOST_AWAY\""), heard.getFirst());
        job.execute();
        assertEquals("LOBBY", jdbc.queryForObject("SELECT state FROM game_sessions WHERE id = ?", String.class,
                game.id()));
        host.disconnect();
        alex.disconnect();
    }

    /** Spring sends a topic's events on several threads unless told to keep their order. */
    @Test
    void eventsReachABrowserInTheOrderTheyWereSent() {
        assertTrue(brokerHandler.isPreservePublishOrder());
    }

    /** As if the host's last watcher had left this long ago. */
    private void awayFor(Game game, String interval) {
        jdbc.update("UPDATE game_sessions SET host_disconnected_at = now() - CAST(? AS INTERVAL) WHERE id = ?",
                interval, game.id());
    }
}
