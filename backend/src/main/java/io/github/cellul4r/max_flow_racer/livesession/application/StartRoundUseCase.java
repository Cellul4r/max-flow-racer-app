package io.github.cellul4r.max_flow_racer.livesession.application;

import java.time.Clock;

import io.github.cellul4r.max_flow_racer.livesession.application.gateway.StartRoundGateway;
import io.github.cellul4r.max_flow_racer.livesession.domain.GameSession;

/**
 * FR-035, FR-036, FR-039: the host starts the next round of their game at the
 * server time. Its 5-second countdown begins, then the round runs for its
 * time limit. The rules live in {@code GameSession}; the gateway asks them
 * under the game's lock.
 */
public final class StartRoundUseCase {
    private final StartRoundGateway rounds;
    private final Clock clock;

    public StartRoundUseCase(StartRoundGateway rounds, Clock clock) {
        if (rounds == null || clock == null) {
            throw new IllegalArgumentException("Start round dependencies must not be null");
        }
        this.rounds = rounds;
        this.clock = clock;
    }

    public GameSession execute(long hostId, long sessionId, int roundNumber) {
        SessionInputIds.requirePositive(hostId, "Host ID");
        SessionInputIds.requirePositive(sessionId, "Session ID");
        SessionInputIds.requirePositive(roundNumber, "Round number");
        return rounds.startRound(sessionId, hostId, roundNumber, clock.instant()).sessionOrThrow();
    }
}
