package io.github.cellul4r.max_flow_racer.livesession.application.error.player;

import java.io.Serial;

import io.github.cellul4r.max_flow_racer.livesession.application.error.NotFoundException;

/** The player is not an active player in the host's game: never there, already removed, or in another game. */
public final class ParticipantNotFoundException extends NotFoundException {
    @Serial
    private static final long serialVersionUID = 1L;

    public ParticipantNotFoundException() {
        super("That player has already left or was removed.");
    }
}
