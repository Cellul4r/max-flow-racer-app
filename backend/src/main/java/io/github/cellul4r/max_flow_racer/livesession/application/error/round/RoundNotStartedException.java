package io.github.cellul4r.max_flow_racer.livesession.application.error.round;

import java.io.Serial;

import io.github.cellul4r.max_flow_racer.livesession.application.error.ConflictException;

/** A round's live board exists only once the host has started it (LS-6d). */
public final class RoundNotStartedException extends ConflictException {
    @Serial
    private static final long serialVersionUID = 1L;

    public RoundNotStartedException() {
        super("This round hasn't started yet.");
    }
}
