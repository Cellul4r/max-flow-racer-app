package io.github.cellul4r.max_flow_racer.gameplay.application.exception;

import java.io.Serial;

/** A caller-supplied value that is structurally invalid, such as a non-positive ID. */
public final class InvalidAttemptRequestException extends RuntimeException {
    @Serial
    private static final long serialVersionUID = 1L;

    public InvalidAttemptRequestException(String message) {
        super(message);
    }
}
