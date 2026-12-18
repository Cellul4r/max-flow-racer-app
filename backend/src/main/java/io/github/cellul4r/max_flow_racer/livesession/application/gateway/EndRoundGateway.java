package io.github.cellul4r.max_flow_racer.livesession.application.gateway;

import java.time.Instant;

/**
 * The three ways a round ends, all through one end-round transaction (FR-043
 * to FR-048): the host's button, the deadline, and the last verified finish.
 * Each one locks the game, then shuts the round's door, which waits for the
 * attempt saves already inside; it closes the unfinished attempts, stores
 * every attempt's points, and moves the game to BETWEEN_ROUNDS, or to
 * FINISHED after its last round. Ends of one game take turns, so a round is
 * never ended twice: whichever comes second finds it ended.
 */
public interface EndRoundGateway {

    /**
     * The host ends a round of their game (HOST). From the deadline on, the
     * domain records it as TIME_UP at the deadline instead.
     */
    RoundControlResult endByHost(long sessionId, long hostId, int roundNumber, Instant now);

    /** Ends the round as TIME_UP when it is past its deadline; false when it is not, or has already ended. */
    boolean endIfOverdue(long sessionId, int roundNumber, Instant now);

    /**
     * Ends the round as ALL_FINISHED when every active player has a verified
     * finish; false when someone has not, or the round is not running. Found
     * by the round's database ID, which is what gameplay knows.
     */
    boolean endIfAllFinished(long roundId, Instant now);
}
