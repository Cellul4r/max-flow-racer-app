package io.github.cellul4r.max_flow_racer.gameplay.domain.validation.structure;

import java.io.Serial;

/**
 * A move that is not well-formed, in either mode. The message is safe to show
 * the player: it never reveals whether any number is mathematically right.
 * A class because an exception must extend {@link RuntimeException}.
 */
public final class InvalidMoveException extends RuntimeException {
    @Serial
    private static final long serialVersionUID = 1L;

    public InvalidMoveException(String message) {
        super(message);
    }
}
