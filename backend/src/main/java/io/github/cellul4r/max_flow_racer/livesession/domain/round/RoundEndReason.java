package io.github.cellul4r.max_flow_racer.livesession.domain.round;

/** Why a round ended. */
public enum RoundEndReason {
    /** The deadline passed (FR-043); unfinished players get TIMEOUT (FR-045). */
    TIME_UP,
    /** The host ended it by hand (FR-048); unfinished players get ENDED_BY_HOST. */
    HOST,
    /** Every active player has a verified finish (FR-044). */
    ALL_FINISHED
}
