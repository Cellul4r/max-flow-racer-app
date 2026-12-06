package io.github.cellul4r.max_flow_racer.livesession.application.error;

import java.io.Serial;

/** A temporary condition; trying again may work. */
public abstract non-sealed class UnavailableException extends LiveSessionException {
    @Serial
    private static final long serialVersionUID = 1L;

    protected UnavailableException(String message) {
        super(message);
    }

    protected UnavailableException(String message, String field) {
        super(message, field);
    }
}
