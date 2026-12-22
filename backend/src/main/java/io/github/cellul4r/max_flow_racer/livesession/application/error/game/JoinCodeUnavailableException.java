package io.github.cellul4r.max_flow_racer.livesession.application.error.game;

import java.io.Serial;

import io.github.cellul4r.max_flow_racer.livesession.application.error.UnavailableException;

/** Every join code drawn for a launch was already in use; nothing was saved. */
public final class JoinCodeUnavailableException extends UnavailableException {
    @Serial
    private static final long serialVersionUID = 1L;

    public JoinCodeUnavailableException() {
        super("We couldn't create a join code. Please try again.");
    }
}
