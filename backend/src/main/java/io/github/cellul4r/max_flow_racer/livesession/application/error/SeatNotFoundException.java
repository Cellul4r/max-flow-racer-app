package io.github.cellul4r.max_flow_racer.livesession.application.error;

import java.io.Serial;

/** No seat cookie, a malformed one, or one for a removed seat. */
public final class SeatNotFoundException extends SeatRequiredException {
    @Serial
    private static final long serialVersionUID = 1L;

    public SeatNotFoundException() {
        super("You're not in this game. Enter the game PIN to join.");
    }
}
