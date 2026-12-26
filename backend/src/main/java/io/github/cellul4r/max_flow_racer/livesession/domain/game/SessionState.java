package io.github.cellul4r.max_flow_racer.livesession.domain.game;

/** Where a live session is: LOBBY -> IN_ROUND <-> BETWEEN_ROUNDS -> FINISHED. */
public enum SessionState {
    LOBBY,
    IN_ROUND,
    BETWEEN_ROUNDS,
    FINISHED
}
