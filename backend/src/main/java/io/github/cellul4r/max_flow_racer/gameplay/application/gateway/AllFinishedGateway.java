package io.github.cellul4r.max_flow_racer.gameplay.application.gateway;

/**
 * Asked after each verified finish (FR-044): ends the round as ALL_FINISHED
 * when every active player has finished, and does nothing otherwise or when
 * the round has already ended. Live-session implements it, so gameplay never
 * depends on live-session. It runs in its own transaction, after the finish
 * was saved, so it sees that finish.
 */
@FunctionalInterface
public interface AllFinishedGateway {
    void endRoundIfAllFinished(long roundId);
}
