package io.github.cellul4r.max_flow_racer.livesession.application.host;

import java.time.Clock;
import java.time.Instant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import io.github.cellul4r.max_flow_racer.livesession.application.gateway.host.IdleGamesGateway;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.GameSession;

/**
 * One tick of closing forgotten games (LS-8c): a game where no round has
 * started for {@link GameSession#IDLE_LIMIT} closes and gives its join code
 * back, even while its host's page is open; an absent host's game closes much
 * sooner ({@link CloseAbandonedGamesUseCase}). A running round is never cut
 * short. A game that cannot be closed is logged and retried on the next tick
 * while the others go on.
 */
public final class CloseIdleGamesUseCase {
    private static final Logger LOG = LoggerFactory.getLogger(CloseIdleGamesUseCase.class);

    private final IdleGamesGateway games;
    private final GameClosedAnnouncer closedAnnouncer;
    private final Clock clock;

    public CloseIdleGamesUseCase(IdleGamesGateway games, GameClosedAnnouncer closedAnnouncer, Clock clock) {
        if (games == null || closedAnnouncer == null || clock == null) {
            throw new IllegalArgumentException("Close idle games dependencies must not be null");
        }
        this.games = games;
        this.closedAnnouncer = closedAnnouncer;
        this.clock = clock;
    }

    /** What one tick did: games closed, and games to retry. */
    public record IdleGames(int closed, int failed) {
    }

    public IdleGames execute() {
        Instant now = clock.instant();
        int closed = 0;
        int failed = 0;
        for (long gameId : games.findGamesIdleSince(now.minus(GameSession.IDLE_LIMIT))) {
            try {
                if (games.closeIfOpenTooLong(gameId, now)) {
                    closed++;
                    LOG.info("Game {} closed: no round has started for {}", gameId, GameSession.IDLE_LIMIT);
                    closedAnnouncer.announce(gameId);
                }
            } catch (RuntimeException failure) {
                failed++;
                LOG.error("Game {} has been open for too long but could not be closed; the next tick retries it",
                        gameId, failure);
            }
        }
        return new IdleGames(closed, failed);
    }
}
