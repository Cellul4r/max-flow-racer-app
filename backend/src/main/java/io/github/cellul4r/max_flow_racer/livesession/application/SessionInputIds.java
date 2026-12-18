package io.github.cellul4r.max_flow_racer.livesession.application;

import io.github.cellul4r.max_flow_racer.livesession.application.error.InvalidSessionRequestException;

/** Structural checks on caller-supplied identifiers, shared by the session use cases. */
final class SessionInputIds {
    private SessionInputIds() {
    }

    static void requirePositive(long id, String name) {
        if (id <= 0) {
            throw new InvalidSessionRequestException(name + " must be positive");
        }
    }
}
