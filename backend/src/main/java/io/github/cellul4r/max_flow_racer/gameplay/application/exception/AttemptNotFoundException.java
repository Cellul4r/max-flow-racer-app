package io.github.cellul4r.max_flow_racer.gameplay.application.exception;

import java.io.Serial;

/** The player's game could not be found: no attempt was saved and no such round exists. */
public final class AttemptNotFoundException extends RuntimeException {
    @Serial
    private static final long serialVersionUID = 1L;

    public AttemptNotFoundException() {
        super("We couldn't find your game.");
    }
}
