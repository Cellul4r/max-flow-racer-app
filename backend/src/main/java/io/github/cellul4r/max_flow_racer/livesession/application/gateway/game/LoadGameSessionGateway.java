package io.github.cellul4r.max_flow_racer.livesession.application.gateway.game;

import java.util.Optional;

import io.github.cellul4r.max_flow_racer.livesession.domain.game.GameSession;

/** Host-scoped reads of saved sessions. */
public interface LoadGameSessionGateway {

    /** Returns empty for both missing sessions and sessions hosted by someone else. */
    Optional<GameSession> findByIdAndHostId(long id, long hostId);
}
