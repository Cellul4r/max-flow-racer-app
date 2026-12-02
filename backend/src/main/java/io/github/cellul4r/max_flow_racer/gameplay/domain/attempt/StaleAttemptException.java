package io.github.cellul4r.max_flow_racer.gameplay.domain.attempt;

import java.io.Serial;

/** The client acted on an old revision or position; it must reload the current state. Nothing changes. */
public final class StaleAttemptException extends RuntimeException {
    @Serial
    private static final long serialVersionUID = 1L;

    public StaleAttemptException() {
        super("Your game has changed. Reload to continue.");
    }
}
