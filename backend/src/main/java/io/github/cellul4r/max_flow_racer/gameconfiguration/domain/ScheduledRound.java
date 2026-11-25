package io.github.cellul4r.max_flow_racer.gameconfiguration.domain;

/**
 * A round as seen by its schedule: its position and time limit. Input,
 * unsaved, and saved rounds implement it, differing only in how they refer
 * to their problem.
 */
public interface ScheduledRound {

    int roundNumber();

    int timeLimitMinutes();
}
