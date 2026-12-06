package io.github.cellul4r.max_flow_racer.livesession.application.error;

import java.io.Serial;

/** The player has no working seat cookie, so it is not known which seat is theirs. */
public abstract non-sealed class SeatRequiredException extends LiveSessionException {
    @Serial
    private static final long serialVersionUID = 1L;

    protected SeatRequiredException(String message) {
        super(message);
    }

    protected SeatRequiredException(String message, String field) {
        super(message, field);
    }
}
