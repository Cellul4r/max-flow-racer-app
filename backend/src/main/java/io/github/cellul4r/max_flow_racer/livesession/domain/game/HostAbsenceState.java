package io.github.cellul4r.max_flow_racer.livesession.domain.game;

/**
 * What a host's absence means at a given time: PRESENT -> GRACE (2 minutes,
 * players are not told) -> SUSPENDED (5 minutes, players wait for the host)
 * -> CLOSE_DUE (the game closes once no round is running).
 */
public enum HostAbsenceState {
    PRESENT,
    GRACE,
    SUSPENDED,
    CLOSE_DUE
}
