package io.github.cellul4r.max_flow_racer.livesession.application.host;

import java.time.Clock;

import io.github.cellul4r.max_flow_racer.livesession.application.error.game.GameSessionNotFoundException;
import io.github.cellul4r.max_flow_racer.livesession.application.game.SessionInputIds;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.host.EndGameGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.host.EndedGame;
import io.github.cellul4r.max_flow_racer.livesession.application.round.RoundEndAnnouncer;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.GameSession;

/**
 * FR-101: the host ends their game at the server time, at any moment. A
 * running round ends with it (owner, 2026-12-23), and its end is announced
 * first, with its results. Ending a game that has already finished answers
 * with that game and announces nothing, so a double click is harmless.
 */
public final class EndGameByHostUseCase {
    private final EndGameGateway games;
    private final Clock clock;
    private final RoundEndAnnouncer roundAnnouncer;
    private final GameClosedAnnouncer closedAnnouncer;

    public EndGameByHostUseCase(EndGameGateway games, Clock clock, RoundEndAnnouncer roundAnnouncer,
            GameClosedAnnouncer closedAnnouncer) {
        if (games == null || clock == null || roundAnnouncer == null || closedAnnouncer == null) {
            throw new IllegalArgumentException("End game dependencies must not be null");
        }
        this.games = games;
        this.clock = clock;
        this.roundAnnouncer = roundAnnouncer;
        this.closedAnnouncer = closedAnnouncer;
    }

    public GameSession execute(long hostId, long sessionId) {
        SessionInputIds.requirePositive(hostId, "Host ID");
        SessionInputIds.requirePositive(sessionId, "Session ID");
        EndedGame ended = games.endGameByHost(sessionId, hostId, clock.instant())
                .orElseThrow(GameSessionNotFoundException::new);
        ended.endedRound().ifPresent(roundNumber -> roundAnnouncer.announce(sessionId, roundNumber));
        if (ended.closed()) {
            closedAnnouncer.announce(sessionId);
        }
        return ended.game();
    }
}
