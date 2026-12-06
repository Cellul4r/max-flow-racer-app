package io.github.cellul4r.max_flow_racer.livesession.application.error;

import java.io.Serial;

/** The request itself is unusable, such as a PIN that is not 6 digits. */
public abstract non-sealed class InvalidInputException extends LiveSessionException {
    @Serial
    private static final long serialVersionUID = 1L;

    protected InvalidInputException(String message) {
        super(message);
    }

    protected InvalidInputException(String message, String field) {
        super(message, field);
    }
}
