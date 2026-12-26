package io.github.cellul4r.max_flow_racer.gameplay.application.exception;

import java.io.Serial;

/** The request has no active seat: no cookie, or one that is malformed, unknown, removed, or from a game long over. */
public final class NotInGameException extends RuntimeException {
    @Serial
    private static final long serialVersionUID = 1L;

    public NotInGameException() {
        super("You're not in this game. Enter the game PIN to join.");
    }
}
