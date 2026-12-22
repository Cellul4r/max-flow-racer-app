package io.github.cellul4r.max_flow_racer.livesession.application.gateway.game;

import java.util.Optional;

import io.github.cellul4r.max_flow_racer.livesession.domain.game.GameSession;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.NewGameSession;

/** Saves newly launched sessions. */
public interface CreateGameSessionGateway {

    /**
     * Saves the session and its rounds and returns it in the lobby with its new
     * ID. Returns empty, saving nothing, when an unfinished session already uses
     * the join code, so the caller can draw another.
     */
    Optional<GameSession> createIfJoinCodeFree(NewGameSession session);
}
