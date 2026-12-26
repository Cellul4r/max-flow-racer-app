package io.github.cellul4r.max_flow_racer.livesession.application.live;

/**
 * One game's live channel (LS-6a): the one everybody in the game hears, or
 * the host's own.
 */
public record LiveChannel(long sessionId, boolean hostOnly) {

    public LiveChannel {
        if (sessionId <= 0) {
            throw new IllegalArgumentException("Game ID must be positive");
        }
    }

    public static LiveChannel everyone(long sessionId) {
        return new LiveChannel(sessionId, false);
    }

    public static LiveChannel hostOnly(long sessionId) {
        return new LiveChannel(sessionId, true);
    }
}
