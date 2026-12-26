package io.github.cellul4r.max_flow_racer.livesession.application.error.player;

import java.io.Serial;

import io.github.cellul4r.max_flow_racer.livesession.application.error.SeatRequiredException;

/** No seat cookie, a malformed one, or one for a seat that was removed or whose game ended an hour ago or more. */
public final class SeatNotFoundException extends SeatRequiredException {
    @Serial
    private static final long serialVersionUID = 1L;

    public SeatNotFoundException() {
        super("You're not in this game. Enter the game PIN to join.");
    }
}
