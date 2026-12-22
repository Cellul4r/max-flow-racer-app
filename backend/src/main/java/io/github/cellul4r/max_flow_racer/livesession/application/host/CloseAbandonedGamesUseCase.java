package io.github.cellul4r.max_flow_racer.livesession.application.host;

import java.time.Clock;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import io.github.cellul4r.max_flow_racer.livesession.application.gateway.host.AbandonedGamesGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.host.AwayHost;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.live.LiveUpdatesGateway;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.HostAbsence;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.HostAbsenceState;

/**
 * FR-106 to FR-109: one tick of the closing job. Once a host has been away
 * for the 2-minute grace, players are told to wait for them. After 5 more
 * minutes the game closes, unless a round is running: the round ends on its
 * own first, and a later tick closes the game (owner, 2026-12-22). A game
 * that cannot be handled is logged and retried on the next tick while the
 * others go on.
 *
 * <p>Players are told once per absence. Which absences were told is kept in
 * memory between ticks, so after a restart players may be told once more,
 * which changes nothing for them. Ticks must not overlap;
 * the job waits for each one to end.
 */
public final class CloseAbandonedGamesUseCase {
    private static final Logger LOG = LoggerFactory.getLogger(CloseAbandonedGamesUseCase.class);

    private final AbandonedGamesGateway games;
    private final HostPresenceLocks locks;
    private final LiveUpdatesGateway live;
    private final GameClosedAnnouncer closedAnnouncer;
    private final Clock clock;
    private final Set<AwayHost> told = new HashSet<>();

    public CloseAbandonedGamesUseCase(AbandonedGamesGateway games, HostPresenceLocks locks, LiveUpdatesGateway live,
            GameClosedAnnouncer closedAnnouncer, Clock clock) {
        if (games == null || locks == null || live == null || closedAnnouncer == null || clock == null) {
            throw new IllegalArgumentException("Close abandoned games dependencies must not be null");
        }
        this.games = games;
        this.locks = locks;
        this.live = live;
        this.closedAnnouncer = closedAnnouncer;
        this.clock = clock;
    }

    /** What one tick did: games whose players were told to wait, games closed, and games to retry. */
    public record AbandonedGames(int told, int closed, int failed) {
    }

    public AbandonedGames execute() {
        Instant now = clock.instant();
        List<AwayHost> awayHosts = games.findHostsAwaySince(now.minus(HostAbsence.GRACE));
        told.retainAll(Set.copyOf(awayHosts));
        int newlyTold = 0;
        int closed = 0;
        int failed = 0;
        for (AwayHost host : awayHosts) {
            try {
                if (closeIfDue(host, now)) {
                    closed++;
                } else if (tellPlayersOnce(host)) {
                    newlyTold++;
                }
            } catch (RuntimeException failure) {
                failed++;
                LOG.error("Game {} with its host away could not be handled; the next tick retries it",
                        host.gameId(), failure);
            }
        }
        return new AbandonedGames(newlyTold, closed, failed);
    }

    private boolean closeIfDue(AwayHost host, Instant now) {
        if (host.absence().stateAt(now) != HostAbsenceState.CLOSE_DUE || !games.closeIfDue(host.gameId(), now)) {
            return false;
        }
        LOG.info("Game {} closed: its host has been away since {}", host.gameId(), host.since());
        closedAnnouncer.announce(host.gameId());
        return true;
    }

    /** Checked again under the game's lock, so "away" is never sent after the host's "back". */
    private boolean tellPlayersOnce(AwayHost host) {
        if (told.contains(host)) {
            return false;
        }
        locks.withLock(host.gameId(), () -> {
            if (games.isStillAway(host)) {
                live.hostAway(host.gameId(), host.absence());
                told.add(host);
            }
        });
        return told.contains(host);
    }
}
