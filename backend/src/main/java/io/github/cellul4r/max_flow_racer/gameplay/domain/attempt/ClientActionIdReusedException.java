package io.github.cellul4r.max_flow_racer.gameplay.domain.attempt;

import java.io.Serial;

/** The client sent a known action ID with a different action; it must use a new ID. Nothing changes. */
public final class ClientActionIdReusedException extends RuntimeException {
    @Serial
    private static final long serialVersionUID = 1L;

    public ClientActionIdReusedException() {
        super("This action ID was already used for a different action.");
    }
}
