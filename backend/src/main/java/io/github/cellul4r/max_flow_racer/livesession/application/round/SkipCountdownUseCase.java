package io.github.cellul4r.max_flow_racer.livesession.application.round;

import java.time.Clock;
import java.time.Instant;

import io.github.cellul4r.max_flow_racer.livesession.application.game.SessionInputIds;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.live.LiveUpdatesGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.round.SkipCountdownGateway;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.GameSession;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundTiming;

/**
 * The host's "Start now" during a round's countdown (owner, 2026-12-23): the
 * round starts at the server time and still runs for its whole time limit.
 * The rules live in {@code GameSession}; the gateway asks them under the
 * game's lock. The new times are announced, so every browser stops counting
 * down at once. A click that arrives when the countdown is already over
 * changes nothing and is not announced.
 */
public final class SkipCountdownUseCase {
    private final SkipCountdownGateway rounds;
    private final Clock clock;
    private final LiveUpdatesGateway live;

    public SkipCountdownUseCase(SkipCountdownGateway rounds, Clock clock, LiveUpdatesGateway live) {
        if (rounds == null || clock == null || live == null) {
            throw new IllegalArgumentException("Skip countdown dependencies must not be null");
        }
        this.rounds = rounds;
        this.clock = clock;
        this.live = live;
    }

    public GameSession execute(long hostId, long sessionId, int roundNumber) {
        SessionInputIds.requirePositive(hostId, "Host ID");
        SessionInputIds.requirePositive(sessionId, "Session ID");
        SessionInputIds.requirePositive(roundNumber, "Round number");
        Instant now = clock.instant();
        GameSession game = rounds.skipCountdown(sessionId, hostId, roundNumber, now).sessionOrThrow();
        game.rounds().stream()
                .filter(round -> round.roundNumber() == roundNumber)
                .filter(round -> round.timing().map(RoundTiming::startedAt).filter(now::equals).isPresent())
                .findFirst()
                .ifPresent(round -> live.countdownSkipped(sessionId, round));
        return game;
    }
}
