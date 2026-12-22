package io.github.cellul4r.max_flow_racer.livesession.domain.game;

/** Why a game is FINISHED: its last round ended, or it closed because its host never came back (FR-106). */
public enum GameEndReason {
    COMPLETED,
    HOST_LEFT
}
