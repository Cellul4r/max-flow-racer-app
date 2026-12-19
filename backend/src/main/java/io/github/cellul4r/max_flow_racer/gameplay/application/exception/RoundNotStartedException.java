package io.github.cellul4r.max_flow_racer.gameplay.application.exception;

import java.io.Serial;

/** The round is still waiting or counting down, so its graph stays hidden from every player until it starts. */
public final class RoundNotStartedException extends RuntimeException {
    @Serial
    private static final long serialVersionUID = 1L;

    public RoundNotStartedException() {
        super("This round hasn't started yet.");
    }
}
