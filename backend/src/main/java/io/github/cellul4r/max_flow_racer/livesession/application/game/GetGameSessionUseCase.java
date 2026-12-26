package io.github.cellul4r.max_flow_racer.livesession.application.game;

import io.github.cellul4r.max_flow_racer.livesession.application.error.game.GameSessionNotFoundException;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.game.LoadGameSessionGateway;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.GameSession;

/** Reads one session for its host; sessions hosted by someone else are reported as missing. */
public final class GetGameSessionUseCase {
    private final LoadGameSessionGateway sessions;

    public GetGameSessionUseCase(LoadGameSessionGateway sessions) {
        if (sessions == null) {
            throw new IllegalArgumentException("Game session dependencies must not be null");
        }
        this.sessions = sessions;
    }

    public GameSession execute(long hostId, long sessionId) {
        SessionInputIds.requirePositive(hostId, "Host ID");
        SessionInputIds.requirePositive(sessionId, "Session ID");
        return sessions.findByIdAndHostId(sessionId, hostId).orElseThrow(GameSessionNotFoundException::new);
    }
}
