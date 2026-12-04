package io.github.cellul4r.max_flow_racer.livesession.application;

import java.io.Serial;

/** The session is missing or hosted by someone else; both look the same. */
public final class GameSessionNotFoundException extends RuntimeException {
    @Serial
    private static final long serialVersionUID = 1L;

    public GameSessionNotFoundException() {
        super("We couldn't find that game session.");
    }
}
