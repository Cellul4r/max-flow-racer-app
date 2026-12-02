package io.github.cellul4r.max_flow_racer.gameplay.domain.validation.structure;

/**
 * A move that is not well-formed, in either mode. The message is safe to show
 * the player: it never reveals whether any number is mathematically right.
 * A class because an exception must extend {@link RuntimeException}.
 */
public final class InvalidMoveException extends RuntimeException {
    public InvalidMoveException(String message) {
        super(message);
    }
}
