package io.github.cellul4r.max_flow_racer.gameplay.application.gateway;

import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.AttemptStatus;

/**
 * How one player's attempt closes when its round ends: its final status and
 * the points it earned (FR-077 to FR-080). A verified finish keeps its status
 * and gets its points; an attempt still solving closes as TIMEOUT or
 * ENDED_BY_HOST with 0 points.
 */
public record AttemptClosing(long participantId, AttemptStatus status, int points) {

    /** The most a round can earn, as in live-session's {@code RoundScoring}. */
    public static final int MAX_POINTS = 1000;

    public AttemptClosing {
        if (participantId <= 0) {
            throw new IllegalArgumentException("Participant ID must be positive");
        }
        if (status == null || status == AttemptStatus.SOLVING) {
            throw new IllegalArgumentException("A closed attempt must have a final status");
        }
        if (points < 0 || points > MAX_POINTS) {
            throw new IllegalArgumentException("Points must be between 0 and " + MAX_POINTS);
        }
        if (status != AttemptStatus.VERIFIED_FINISHED && points != 0) {
            throw new IllegalArgumentException("Only a verified finish earns points");
        }
    }
}
