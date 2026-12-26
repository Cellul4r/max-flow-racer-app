package io.github.cellul4r.max_flow_racer.livesession.application.gateway.results;

import java.util.Optional;

/**
 * Reads what a game's results are worked out from (LS-4g): the game and the
 * attempts of each round that has ended. Ended rounds never change, so the
 * reads need no lock.
 */
public interface LoadEndedRoundsGateway {

    /** The game and its ended rounds' attempts; empty when there is no such game. */
    Optional<EndedRounds> findEndedRounds(long sessionId);
}
