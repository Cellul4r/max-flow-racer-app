package io.github.cellul4r.max_flow_racer.livesession.domain.round;

import java.time.Instant;

/**
 * When a round ended and why. The round that holds it checks that the time
 * fits the reason (see {@link SessionRound}).
 */
public record RoundEnding(Instant endedAt, RoundEndReason reason) {

    public RoundEnding {
        if (endedAt == null || reason == null) {
            throw new IllegalArgumentException("Round ending values must not be null");
        }
    }
}
