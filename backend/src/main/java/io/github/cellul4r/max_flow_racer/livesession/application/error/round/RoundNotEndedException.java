package io.github.cellul4r.max_flow_racer.livesession.application.error.round;

import java.io.Serial;

import io.github.cellul4r.max_flow_racer.livesession.application.error.ConflictException;

/** A round's results exist only once it has ended (FR-046). */
public final class RoundNotEndedException extends ConflictException {
    @Serial
    private static final long serialVersionUID = 1L;

    public RoundNotEndedException() {
        super("This round's results show once it has ended.");
    }
}
