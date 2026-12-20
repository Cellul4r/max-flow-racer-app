package io.github.cellul4r.max_flow_racer.livesession.presentation.live;

import java.time.Instant;

/**
 * The one envelope of every live event (LS-6): what happened, in which game,
 * the server's time when it was sent (so a browser can correct its clock, as
 * with serverTime in the HTTP views), and the event's data, which reuses the
 * HTTP response shapes where one fits.
 */
public record LiveEvent<T>(LiveEventType type, long gameId, Instant serverTime, T data) {

    public LiveEvent {
        if (type == null || serverTime == null || data == null) {
            throw new IllegalArgumentException("Live event values must not be null");
        }
        if (gameId <= 0) {
            throw new IllegalArgumentException("Game ID must be positive");
        }
    }
}
