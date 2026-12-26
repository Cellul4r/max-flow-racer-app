package io.github.cellul4r.max_flow_racer.livesession.application.round;

import java.time.Clock;

import io.github.cellul4r.max_flow_racer.livesession.application.game.SessionInputIds;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.live.LiveUpdatesGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.round.StartRoundGateway;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.GameSession;

/**
 * FR-035, FR-036, FR-039: the host starts the next round of their game at the
 * server time. Its 5-second countdown begins, then the round runs for its
 * time limit. The rules live in {@code GameSession}; the gateway asks them
 * under the game's lock. The countdown is announced with the round's times,
 * so every browser counts down to the same instant (LS-6c).
 */
public final class StartRoundUseCase {
    private final StartRoundGateway rounds;
    private final Clock clock;
    private final LiveUpdatesGateway live;

    public StartRoundUseCase(StartRoundGateway rounds, Clock clock, LiveUpdatesGateway live) {
        if (rounds == null || clock == null || live == null) {
            throw new IllegalArgumentException("Start round dependencies must not be null");
        }
        this.rounds = rounds;
        this.clock = clock;
        this.live = live;
    }

    public GameSession execute(long hostId, long sessionId, int roundNumber) {
        SessionInputIds.requirePositive(hostId, "Host ID");
        SessionInputIds.requirePositive(sessionId, "Session ID");
        SessionInputIds.requirePositive(roundNumber, "Round number");
        GameSession started = rounds.startRound(sessionId, hostId, roundNumber, clock.instant()).sessionOrThrow();
        started.rounds().stream()
                .filter(round -> round.roundNumber() == roundNumber)
                .findFirst()
                .ifPresent(round -> live.countdownStarted(sessionId, round));
        return started;
    }
}
