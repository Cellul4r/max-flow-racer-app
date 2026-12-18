package io.github.cellul4r.max_flow_racer.livesession.application;

import java.time.Clock;
import java.time.Instant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import io.github.cellul4r.max_flow_racer.livesession.application.gateway.DueRound;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.EndRoundGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.RoundTimerGateway;

/**
 * FR-043, FR-045: one tick of the deadline job. Every round past its
 * deadline ends as TIME_UP, each in its own transaction, so one round that
 * cannot be closed is logged and retried on the next tick while the others
 * still close. Then rounds whose countdown is over are saved as ACTIVE.
 * Player actions never wait for this: they are judged by the round's times.
 */
public final class CloseDueRoundsUseCase {
    private static final Logger LOG = LoggerFactory.getLogger(CloseDueRoundsUseCase.class);

    private final RoundTimerGateway timer;
    private final EndRoundGateway rounds;
    private final Clock clock;

    public CloseDueRoundsUseCase(RoundTimerGateway timer, EndRoundGateway rounds, Clock clock) {
        if (timer == null || rounds == null || clock == null) {
            throw new IllegalArgumentException("Close due rounds dependencies must not be null");
        }
        this.timer = timer;
        this.rounds = rounds;
        this.clock = clock;
    }

    /** What one tick did. */
    public record ClosedRounds(int ended, int failed, int activated) {
    }

    public ClosedRounds execute() {
        Instant now = clock.instant();
        int ended = 0;
        int failed = 0;
        for (DueRound due : timer.findOverdueRounds(now)) {
            try {
                if (rounds.endIfOverdue(due.sessionId(), due.roundNumber(), now)) {
                    ended++;
                    LOG.info("Round {} of game {} ended: time is up", due.roundNumber(), due.sessionId());
                }
            } catch (RuntimeException failure) {
                failed++;
                LOG.error("Round {} of game {} could not be closed; the next tick retries it",
                        due.roundNumber(), due.sessionId(), failure);
            }
        }
        return new ClosedRounds(ended, failed, timer.activateStartedRounds(now));
    }
}
