package io.github.cellul4r.max_flow_racer.livesession.application.round;

import java.time.Clock;

import io.github.cellul4r.max_flow_racer.livesession.application.game.SessionInputIds;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.round.EndRoundGateway;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.GameSession;

/**
 * FR-048: the host ends a running round of their game at the server time,
 * also during its countdown. Unfinished attempts close as ENDED_BY_HOST with
 * 0 points and finishers keep their points; after the deadline, the round
 * counts as timed out instead. The rules live in {@code GameSession}; the
 * gateway asks them under the game's lock. The end is announced with the
 * round's results, and the game's after its last round (LS-6c).
 */
public final class EndRoundByHostUseCase {
    private final EndRoundGateway rounds;
    private final Clock clock;
    private final RoundEndAnnouncer announcer;

    public EndRoundByHostUseCase(EndRoundGateway rounds, Clock clock, RoundEndAnnouncer announcer) {
        if (rounds == null || clock == null || announcer == null) {
            throw new IllegalArgumentException("End round dependencies must not be null");
        }
        this.rounds = rounds;
        this.clock = clock;
        this.announcer = announcer;
    }

    public GameSession execute(long hostId, long sessionId, int roundNumber) {
        SessionInputIds.requirePositive(hostId, "Host ID");
        SessionInputIds.requirePositive(sessionId, "Session ID");
        SessionInputIds.requirePositive(roundNumber, "Round number");
        GameSession ended = rounds.endByHost(sessionId, hostId, roundNumber, clock.instant()).sessionOrThrow();
        announcer.announce(sessionId, roundNumber);
        return ended;
    }
}
