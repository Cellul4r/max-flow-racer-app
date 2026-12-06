package io.github.cellul4r.max_flow_racer.livesession.application.error;

import java.io.Serial;

/** What the request names does not exist, or belongs to someone else and looks missing. */
public abstract non-sealed class NotFoundException extends LiveSessionException {
    @Serial
    private static final long serialVersionUID = 1L;

    protected NotFoundException(String message) {
        super(message);
    }

    protected NotFoundException(String message, String field) {
        super(message, field);
    }
}
