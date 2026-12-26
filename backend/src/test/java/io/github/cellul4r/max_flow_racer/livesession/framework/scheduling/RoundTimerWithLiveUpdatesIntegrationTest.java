package io.github.cellul4r.max_flow_racer.livesession.framework.scheduling;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import io.github.cellul4r.max_flow_racer.support.LiveGameSteps;
import io.github.cellul4r.max_flow_racer.support.LiveGameSteps.Game;
import io.github.cellul4r.max_flow_racer.support.PostgresContainerTest;

/**
 * The deadline job still runs next to the live-update broker (LS-6a): STOMP
 * brings a task scheduler of its own, and the job must keep ticking with it.
 * The job is switched on only here (the test profile turns it off), and the
 * context is closed afterwards, so it cannot end rounds that other test
 * classes move into the past.
 */
@SpringBootTest(properties = {"max-flow-racer.round-timer.enabled=true",
        "max-flow-racer.development-host.enabled=true",
        "max-flow-racer.round-timer.interval=200ms"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class RoundTimerWithLiveUpdatesIntegrationTest extends PostgresContainerTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    /** Two rounds: a TIME_UP round ends at its deadline, and only round 1 ends, so the game goes on. */
    @Test
    void theJobEndsARoundWhoseTimeIsUp() throws Exception {
        LiveGameSteps steps = new LiveGameSteps(mvc, jdbc);
        Game game = steps.launch(2);
        steps.join(game, "Alex");
        steps.startRound(game, 1).andExpect(status().isOk());
        steps.moveRoundIntoThePast(game, 1);

        assertEquals("TIME_UP", awaitEndReason(game));
    }

    private String awaitEndReason(Game game) throws InterruptedException {
        long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < until) {
            String reason = jdbc.queryForObject(
                    "SELECT end_reason FROM session_rounds WHERE session_id = ? AND round_number = 1",
                    String.class, game.id());
            if (reason != null) {
                return reason;
            }
            Thread.sleep(100);
        }
        return "still running";
    }
}
