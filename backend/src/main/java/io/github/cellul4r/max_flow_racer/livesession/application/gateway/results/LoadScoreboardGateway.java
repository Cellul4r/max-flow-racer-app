package io.github.cellul4r.max_flow_racer.livesession.application.gateway.results;

import java.util.Optional;

/** Reads what a round's live board needs (LS-6d), in one read-only transaction. */
@FunctionalInterface
public interface LoadScoreboardGateway {

    /** Empty when the game does not exist; a round the game lacks has no attempts. */
    Optional<ScoreboardSource> findScoreboard(long sessionId, int roundNumber);
}
