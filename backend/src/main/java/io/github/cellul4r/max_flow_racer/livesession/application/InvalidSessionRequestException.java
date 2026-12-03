package io.github.cellul4r.max_flow_racer.livesession.application;

import java.io.Serial;

/** A caller-supplied value is structurally invalid, such as a non-positive ID. */
public final class InvalidSessionRequestException extends RuntimeException {
    @Serial
    private static final long serialVersionUID = 1L;

    public InvalidSessionRequestException(String message) {
        super(message);
    }
}
