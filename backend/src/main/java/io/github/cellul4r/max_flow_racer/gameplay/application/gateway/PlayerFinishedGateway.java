package io.github.cellul4r.max_flow_racer.gameplay.application.gateway;

/**
 * Told after each verified finish, retries included: "a player of this round
 * just finished; do what follows". Live-session implements it, so gameplay
 * never depends on live-session: it announces the host's live board (FR-081,
 * LS-6d), then ends the round as ALL_FINISHED once every active player has
 * finished (FR-044), and does nothing more when the round has already ended.
 * It runs after the finish was saved, so it sees that finish.
 */
@FunctionalInterface
public interface PlayerFinishedGateway {
    void playerFinished(long roundId);
}
