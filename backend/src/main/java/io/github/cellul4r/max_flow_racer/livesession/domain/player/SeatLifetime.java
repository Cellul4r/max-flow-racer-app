package io.github.cellul4r.max_flow_racer.livesession.domain.player;

import java.time.Duration;
import java.time.Instant;

/**
 * How long a player's seat works (FR-103; owner, 2026-12-22): as long as the
 * game is unfinished, however old it is, and for an hour after it ends, so
 * everyone can still read the results. Nothing is stored for it: the game's
 * end time is enough.
 */
public final class SeatLifetime {

    /** How long after the game's end its seats still work. */
    public static final Duration AFTER_GAME = Duration.ofHours(1);

    private SeatLifetime() {
    }

    /** A finished game's seats work at {@code now} only if the game ended after this moment. */
    public static Instant endedAfter(Instant now) {
        if (now == null) {
            throw new IllegalArgumentException("Time must not be null");
        }
        return now.minus(AFTER_GAME);
    }
}
