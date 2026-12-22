package io.github.cellul4r.max_flow_racer.livesession.application.game;

import io.github.cellul4r.max_flow_racer.livesession.application.error.game.InvalidSessionRequestException;

/** Structural checks on caller-supplied identifiers, shared by the session use cases. */
public final class SessionInputIds {
    private SessionInputIds() {
    }

    public static void requirePositive(long id, String name) {
        if (id <= 0) {
            throw new InvalidSessionRequestException(name + " must be positive");
        }
    }
}
