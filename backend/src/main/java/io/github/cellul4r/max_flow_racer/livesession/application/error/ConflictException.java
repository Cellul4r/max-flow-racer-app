package io.github.cellul4r.max_flow_racer.livesession.application.error;

import java.io.Serial;

/** The request is allowed in general but not in the game's current state. */
public abstract non-sealed class ConflictException extends LiveSessionException {
    @Serial
    private static final long serialVersionUID = 1L;

    protected ConflictException(String message) {
        super(message);
    }

    protected ConflictException(String message, String field) {
        super(message, field);
    }
}
