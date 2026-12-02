package io.github.cellul4r.max_flow_racer.gameplay.domain.attempt;

/** Where a player's attempt at one round stands. Only {@code SOLVING} accepts actions. */
public enum AttemptStatus {
    /** Still working on the round. */
    SOLVING,
    /** The final answer was verified correct (FR-061). */
    VERIFIED_FINISHED,
    /** The round timer ran out before a verified finish (FR-045). */
    TIMEOUT,
    /** The host ended the round by hand while the player was still solving (FR-048); formerly "DNF". */
    ENDED_BY_HOST
}
