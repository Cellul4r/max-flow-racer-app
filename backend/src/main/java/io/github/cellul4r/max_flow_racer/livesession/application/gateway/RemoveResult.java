package io.github.cellul4r.max_flow_racer.livesession.application.gateway;

import java.util.function.Supplier;

import io.github.cellul4r.max_flow_racer.livesession.application.error.GameSessionNotFoundException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.LiveSessionException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.NotInLobbyException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.ParticipantNotFoundException;

/**
 * What {@link LobbyPlayersGateway#removeFromLobby} found. Each outcome knows
 * the host-facing error it means, so callers need no switch.
 */
public enum RemoveResult {
    REMOVED(null),
    NO_SESSION(GameSessionNotFoundException::new),
    NOT_IN_LOBBY(NotInLobbyException::forRemoval),
    NO_PLAYER(ParticipantNotFoundException::new);

    private final Supplier<? extends LiveSessionException> error;

    RemoveResult(Supplier<? extends LiveSessionException> error) {
        this.error = error;
    }

    /** Does nothing when the player was removed; otherwise throws the error that explains why not. */
    public void throwIfNotRemoved() {
        if (error != null) {
            throw error.get();
        }
    }
}
