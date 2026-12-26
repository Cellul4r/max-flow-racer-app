package io.github.cellul4r.max_flow_racer.gameplay.application.exception;

import java.io.Serial;

/** The player's game has no round with the number in the request. */
public final class UnknownRoundException extends RuntimeException {
    @Serial
    private static final long serialVersionUID = 1L;

    public UnknownRoundException() {
        super("This game has no round with that number.");
    }
}
