package io.github.cellul4r.max_flow_racer.gameplay.application.gateway;

import java.util.Optional;

/**
 * Looks up a round's graph and mode. The runner uses it to start an attempt on
 * the player's first action, and the attempt adapter to rebuild a saved one.
 * The live-session module implements this port, so gameplay never depends on
 * live-session.
 */
public interface RoundProblemGateway {

    /** The round's graph and its session's mode; empty when no such round exists. */
    Optional<RoundProblem> find(long roundId);
}
