package io.github.cellul4r.max_flow_racer.gameplay.application;

import java.io.Serial;

/** An attempt that is missing or belongs to another participant; both look the same to the caller. */
public final class AttemptNotFoundException extends RuntimeException {
    @Serial
    private static final long serialVersionUID = 1L;

    public AttemptNotFoundException() {
        super("We couldn't find your game.");
    }
}
