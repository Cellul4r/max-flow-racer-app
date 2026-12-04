package io.github.cellul4r.max_flow_racer.livesession.domain;

import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.ScheduledRound;

/**
 * A round frozen into a session: its number, problem, and time limit copied
 * from the configuration (FR-018), and where it is in its lifecycle. Numbering
 * and time-limit rules belong to the {@code RoundSchedule} that holds it.
 */
public record SessionRound(int roundNumber, long problemId, int timeLimitMinutes, RoundState state)
        implements ScheduledRound {

    public SessionRound {
        if (problemId <= 0) {
            throw new IllegalArgumentException("Problem ID must be positive");
        }
        if (state == null) {
            throw new IllegalArgumentException("Round state must not be null");
        }
    }
}
