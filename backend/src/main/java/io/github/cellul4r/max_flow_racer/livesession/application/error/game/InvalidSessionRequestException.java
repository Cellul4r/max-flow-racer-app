package io.github.cellul4r.max_flow_racer.livesession.application.error.game;

import java.io.Serial;

import io.github.cellul4r.max_flow_racer.livesession.application.error.InvalidInputException;

/** A caller-supplied value is structurally invalid, such as a non-positive ID. */
public final class InvalidSessionRequestException extends InvalidInputException {
    @Serial
    private static final long serialVersionUID = 1L;

    public InvalidSessionRequestException(String message) {
        super(message);
    }
}
