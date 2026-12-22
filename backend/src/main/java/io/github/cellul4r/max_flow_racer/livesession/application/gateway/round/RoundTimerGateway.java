package io.github.cellul4r.max_flow_racer.livesession.application.gateway.round;

import java.time.Instant;
import java.util.List;

/**
 * What the deadline job reads and catches up on. Deadlines are stored with
 * the rounds, not kept in memory, so after a restart the first tick still
 * finds the rounds that ran out while the server was down.
 */
public interface RoundTimerGateway {

    /** Rounds still running whose deadline is at or before {@code now}, the earliest deadline first. */
    List<RoundPlace> findOverdueRounds(Instant now);

    /**
     * Saves ACTIVE for every round still stored as COUNTDOWN whose start is at
     * or before {@code now}; returns how many changed. Decisions never wait for
     * this: they read the round's times (FR-042).
     */
    int activateStartedRounds(Instant now);
}
