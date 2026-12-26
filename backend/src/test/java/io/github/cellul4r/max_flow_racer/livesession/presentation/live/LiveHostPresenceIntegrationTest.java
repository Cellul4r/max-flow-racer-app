package io.github.cellul4r.max_flow_racer.livesession.presentation.live;

import static io.github.cellul4r.max_flow_racer.support.LiveTestClient.eventsUntil;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.sql.Timestamp;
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

import io.github.cellul4r.max_flow_racer.support.LiveGameSteps;
import io.github.cellul4r.max_flow_racer.support.LiveGameSteps.Game;
import io.github.cellul4r.max_flow_racer.support.LiveTestClient;
import io.github.cellul4r.max_flow_racer.support.LiveTestClient.Connection;
import io.github.cellul4r.max_flow_racer.support.PostgresContainerTest;

/**
 * LS-7c against the real server: a host is present for a game while one of
 * their connections watches its host channel (owner, 2026-12-22). Their last
 * watcher leaving stores when they left; watching again clears it, and tells
 * players the host is back only after the 2-minute grace (FR-104 to FR-106).
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT,
        properties = "max-flow-racer.development-host.enabled=true")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class LiveHostPresenceIntegrationTest extends PostgresContainerTest {
    private static final long WAIT_MILLIS = LiveTestClient.WAIT_SECONDS * 1000;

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
    void theHostIsAwayFromTheLaunchUntilTheyFirstWatch() throws Exception {
        Game game = steps.launch(1);
        assertEquals(jdbc.queryForObject("SELECT launched_at FROM game_sessions WHERE id = ?", Timestamp.class,
                game.id()), hostDisconnectedAt(game));

        Connection host = live.asHost(game.host());
        host.listen(LiveTopics.host(game.id()));

        awaitHostPresent(game);
        host.disconnect();
    }

    @Test
    void theHostIsAwayFromTheirLastWatcherLeavingUntilTheyWatchAgain() throws Exception {
        Game game = steps.launch(1);
        Connection firstTab = live.asHost(game.host());
        firstTab.listen(LiveTopics.host(game.id()));
        awaitHostPresent(game);
        Connection secondTab = live.asHost(game.host());
        secondTab.listen(LiveTopics.host(game.id()));

        secondTab.disconnect();
        firstTab.disconnect();
        Timestamp left = awaitHostAway(game);

        Connection back = live.asHost(game.host());
        back.listen(LiveTopics.host(game.id()));
        awaitHostPresent(game);
        assertNotNull(left);
        back.disconnect();
    }

    @Test
    void playersHearTheHostIsBackOnlyAfterTheGrace() throws Exception {
        Game game = steps.launch(1);
        steps.moveLaunchIntoThePast(game);
        Connection alex = live.asPlayer(steps.join(game, "Alex").cookie());
        BlockingQueue<String> alexHears = alex.listen(LiveTopics.game(game.id()));

        awayFor(game, "30 seconds");
        Connection duringGrace = live.asHost(game.host());
        duringGrace.listen(LiveTopics.host(game.id()));
        awaitHostPresent(game);
        duringGrace.disconnect();
        awaitHostAway(game);

        awayFor(game, "3 minutes");
        Connection afterGrace = live.asHost(game.host());
        afterGrace.listen(LiveTopics.host(game.id()));

        List<String> heard = eventsUntil(alexHears, "HOST_BACK");
        assertEquals(1, heard.size(), "returning during the grace said nothing: " + heard);
        awaitHostPresent(game);
        afterGrace.disconnect();
        alex.disconnect();
    }

    @Test
    void aRefusedSubscriptionChangesNothing() throws Exception {
        Game game = steps.launch(1);
        Game theirs = steps.launch(1);
        steps.moveLaunchIntoThePast(game);
        awayFor(game, "30 seconds");
        Timestamp left = hostDisconnectedAt(game);
        Connection otherHost = live.asHost(theirs.host());

        otherHost.subscribe(LiveTopics.host(game.id()));

        otherHost.nextError();
        otherHost.awaitClosed();
        assertEquals(left, hostDisconnectedAt(game));
    }

    /** As if the host's last watcher had left this long ago. */
    private void awayFor(Game game, String interval) {
        jdbc.update("UPDATE game_sessions SET host_disconnected_at = now() - CAST(? AS INTERVAL) WHERE id = ?",
                interval, game.id());
    }

    private Timestamp hostDisconnectedAt(Game game) {
        return jdbc.queryForObject("SELECT host_disconnected_at FROM game_sessions WHERE id = ?", Timestamp.class,
                game.id());
    }

    private Timestamp awaitHostAway(Game game) throws InterruptedException {
        long deadline = System.currentTimeMillis() + WAIT_MILLIS;
        while (System.currentTimeMillis() < deadline) {
            Timestamp left = hostDisconnectedAt(game);
            if (left != null) {
                return left;
            }
            Thread.sleep(50);
        }
        throw new AssertionError("The host of game " + game.id() + " was never stored as away");
    }

    private void awaitHostPresent(Game game) throws InterruptedException {
        long deadline = System.currentTimeMillis() + WAIT_MILLIS;
        while (System.currentTimeMillis() < deadline) {
            if (hostDisconnectedAt(game) == null) {
                return;
            }
            Thread.sleep(50);
        }
        throw new AssertionError("The host of game " + game.id() + " was never stored as present");
    }
}
