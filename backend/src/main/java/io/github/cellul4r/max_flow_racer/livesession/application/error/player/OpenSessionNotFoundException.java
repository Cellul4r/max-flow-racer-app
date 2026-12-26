package io.github.cellul4r.max_flow_racer.livesession.application.error.player;

import java.io.Serial;

import io.github.cellul4r.max_flow_racer.livesession.application.error.NotFoundException;

/** No unfinished game uses the join code. */
public final class OpenSessionNotFoundException extends NotFoundException {
    @Serial
    private static final long serialVersionUID = 1L;

    public OpenSessionNotFoundException() {
        super("No open game with this PIN. Check the PIN on the screen.", "joinCode");
    }
}
