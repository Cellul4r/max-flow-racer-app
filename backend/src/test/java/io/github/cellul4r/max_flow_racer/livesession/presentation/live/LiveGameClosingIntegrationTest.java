package io.github.cellul4r.max_flow_racer.livesession.presentation.live;

import static io.github.cellul4r.max_flow_racer.support.LiveTestClient.eventsUntil;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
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

import io.github.cellul4r.max_flow_racer.livesession.application.host.CloseIdleGamesUseCase;
import io.github.cellul4r.max_flow_racer.support.LiveGameSteps;
import io.github.cellul4r.max_flow_racer.support.LiveGameSteps.Game;
import io.github.cellul4r.max_flow_racer.support.LiveGameSteps.Seat;
import io.github.cellul4r.max_flow_racer.support.LiveTestClient;
import io.github.cellul4r.max_flow_racer.support.LiveTestClient.Connection;
import io.github.cellul4r.max_flow_racer.support.PostgresContainerTest;
import io.github.cellul4r.max_flow_racer.support.ReferencePlayer;
import jakarta.servlet.http.Cookie;

/**
 * LS-8 against the real server and database, with the host's page open: the
 * host ends the game during a round (FR-101), and a forgotten game closes by
 * itself. The background job is off in tests, so the test runs its tick.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT,
        properties = "max-flow-racer.development-host.enabled=true")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class LiveGameClosingIntegrationTest extends PostgresContainerTest {

    @LocalServerPort
    private int port;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private SimpMessagingTemplate broker;

    @Autowired
    private CloseIdleGamesUseCase job;

    private LiveTestClient live;
    private LiveGameSteps steps;

    @BeforeEach
    void setUp() {
        live = new LiveTestClient(port, broker);
        steps = new LiveGameSteps(mvc, jdbc);
    }

    @Test
    void theHostEndsAGameDuringItsFirstRound() throws Exception {
        Game game = steps.launch(2);
        steps.moveLaunchIntoThePast(game);
        Seat ana = steps.join(game, "Ana");
        Seat ben = steps.join(game, "Ben");
        Connection host = live.asHost(game.host());
        BlockingQueue<String> hostHears = host.listen(LiveTopics.game(game.id()));
        Connection benListens = live.asPlayer(ben.cookie());
        BlockingQueue<String> benHears = benListens.listen(LiveTopics.game(game.id()));
        steps.startRound(game, 1).andExpect(status().isOk());
        steps.skipTheCountdown(game, 1);
        new ReferencePlayer(mvc).finish(new Cookie("mfr_seat", ana.cookie()), 1);

        steps.endGame(game).andExpect(status().isOk())
                .andExpect(jsonPath("$.state", is("FINISHED")))
                .andExpect(jsonPath("$.endReason", is("ENDED_BY_HOST")))
                .andExpect(jsonPath("$.rounds[0].endReason", is("HOST")))
                .andExpect(jsonPath("$.rounds[1].state", is("PENDING")));
        steps.endGame(game).andExpect(status().isOk()).andExpect(jsonPath("$.endReason", is("ENDED_BY_HOST")));

        for (BlockingQueue<String> hears : List.of(hostHears, benHears)) {
            List<String> heard = eventsUntil(hears, "GAME_CLOSED");
            assertEquals(3, heard.size(), "the countdown, the round's end, and the game's: " + heard);
            assertTrue(heard.get(1).contains("\"ROUND_ENDED\""), heard.get(1));
            assertTrue(heard.get(2).contains("\"Ana\"") && heard.get(2).contains("\"FINISHED\""), heard.get(2));
        }
        steps.results(game).andExpect(status().isOk())
                .andExpect(jsonPath("$.endedRounds.length()", is(1)))
                .andExpect(jsonPath("$.standings[0].nickname", is("Ana")))
                .andExpect(jsonPath("$.standings[1].totalPoints", is(0)));
        steps.playerView(ben).andExpect(status().isOk()).andExpect(jsonPath("$.endReason", is("ENDED_BY_HOST")));
        mvc.perform(get("/api/join-codes/" + game.pin())).andExpect(status().isNotFound());
        host.disconnect();
        benListens.disconnect();
    }

    @Test
    void onlyTheHostCanEndTheirGame() throws Exception {
        Game game = steps.launch(1);

        steps.endGame(new Game(game.host() + 1, game.id(), game.pin())).andExpect(status().isNotFound());

        steps.hostView(game).andExpect(jsonPath("$.state", is("LOBBY")));
    }

    @Test
    void aForgottenLobbyClosesAlthoughItsHostsPageIsStillOpen() throws Exception {
        Game game = steps.launch(1);
        Seat ana = steps.join(game, "Ana");
        Connection host = live.asHost(game.host());
        host.listen(LiveTopics.host(game.id()));
        BlockingQueue<String> hostHears = host.listen(LiveTopics.game(game.id()));

        launchedAgo(game, "7 hours 59 minutes");
        job.execute();
        steps.hostView(game).andExpect(jsonPath("$.state", is("LOBBY")));
        launchedAgo(game, "8 hours");
        job.execute();

        assertEquals(1, eventsUntil(hostHears, "GAME_CLOSED").size());
        steps.hostView(game).andExpect(jsonPath("$.state", is("FINISHED")))
                .andExpect(jsonPath("$.endReason", is("OPEN_TOO_LONG")));
        steps.playerView(ana).andExpect(jsonPath("$.endReason", is("OPEN_TOO_LONG")));
        mvc.perform(get("/api/join-codes/" + game.pin())).andExpect(status().isNotFound());
        host.disconnect();
    }

    private void launchedAgo(Game game, String interval) {
        jdbc.update("UPDATE game_sessions SET launched_at = now() - CAST(? AS INTERVAL) WHERE id = ?", interval,
                game.id());
    }
}
