package io.github.cellul4r.max_flow_racer.livesession.domain.game;

/** Why a game is FINISHED. Every reason except COMPLETED leaves rounds that were never started. */
public enum GameEndReason {
    /** Its last round ended (FR-047). */
    COMPLETED,
    /** Its host went away and never came back (FR-106). */
    HOST_LEFT,
    /** Its host ended it early (FR-101). */
    ENDED_BY_HOST,
    /** No round started for {@link GameSession#IDLE_LIMIT} (owner, 2026-12-23). */
    OPEN_TOO_LONG
}
