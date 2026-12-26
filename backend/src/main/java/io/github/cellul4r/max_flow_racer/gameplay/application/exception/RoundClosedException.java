package io.github.cellul4r.max_flow_racer.gameplay.application.exception;

import java.io.Serial;

/** The attempt's round no longer accepts actions; the server decides when it ends (FR-042). */
public final class RoundClosedException extends RuntimeException {
    @Serial
    private static final long serialVersionUID = 1L;

    public RoundClosedException() {
        super("This round has ended.");
    }
}
