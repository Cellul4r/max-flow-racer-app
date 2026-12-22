package io.github.cellul4r.max_flow_racer.livesession.application;

import java.time.Clock;
import java.time.Instant;
import java.util.function.BooleanSupplier;

import io.github.cellul4r.max_flow_racer.livesession.application.gateway.HostPresenceGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.HostWatchersGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.LiveUpdatesGateway;
import io.github.cellul4r.max_flow_racer.livesession.domain.HostAbsenceState;

/**
 * Keeps track of whether each game's host is present (LS-7c, FR-104,
 * FR-105): while one of their connections watches the game's host channel
 * (owner, 2026-12-22). A launched game counts its host as away until they
 * first watch it. The last watcher leaving records when the host left;
 * the first watcher coming back ends the absence and, if players had been
 * told to wait because the 2-minute grace had passed, tells them the host is
 * back. During the grace players hear nothing, so a host reload goes
 * unnoticed.
 *
 * <p>One game at a time: the watcher change and the write it leads to happen
 * while this game's turn is held, so a disconnect and a quick reconnect on
 * two threads are written in the order they happened and never leave a
 * watching host marked as away. The turns are in memory, which fits the one
 * backend instance the architecture runs, like the watchers themselves.
 */
public final class TrackHostPresenceUseCase {
    private static final int TURNS = 64;

    private final HostWatchersGateway watchers;
    private final HostPresenceGateway presence;
    private final LiveUpdatesGateway live;
    private final Clock clock;
    private final Object[] turns = new Object[TURNS];

    public TrackHostPresenceUseCase(HostWatchersGateway watchers, HostPresenceGateway presence,
            LiveUpdatesGateway live, Clock clock) {
        if (watchers == null || presence == null || live == null || clock == null) {
            throw new IllegalArgumentException("Host presence dependencies must not be null");
        }
        this.watchers = watchers;
        this.presence = presence;
        this.live = live;
        this.clock = clock;
        for (int turn = 0; turn < TURNS; turn++) {
            turns[turn] = new Object();
        }
    }

    /** The host subscribed to the game's host channel. */
    public void watching(LiveViewer.Host host, long sessionId, String connectionId, String subscriptionId) {
        requireHost(host);
        requireId(connectionId);
        requireId(subscriptionId);
        synchronized (turnOf(sessionId)) {
            if (watchers.watching(sessionId, connectionId, subscriptionId)) {
                returned(host, sessionId);
            }
        }
    }

    /** The host unsubscribed; it matters only for a subscription to a game's host channel. */
    public void stoppedWatching(LiveViewer.Host host, String connectionId, String subscriptionId) {
        requireHost(host);
        requireId(connectionId);
        requireId(subscriptionId);
        watchers.gameOf(connectionId, subscriptionId).ifPresent(sessionId -> leaveIf(host, sessionId,
                () -> watchers.stopped(sessionId, connectionId, subscriptionId)));
    }

    /** The host's connection closed, ending every watch it held. */
    public void disconnected(LiveViewer.Host host, String connectionId) {
        requireHost(host);
        requireId(connectionId);
        for (long sessionId : watchers.gamesOf(connectionId)) {
            leaveIf(host, sessionId, () -> watchers.stoppedAll(sessionId, connectionId));
        }
    }

    private void returned(LiveViewer.Host host, long sessionId) {
        Instant now = clock.instant();
        presence.hostReturned(sessionId, host.hostId())
                .filter(absence -> absence.stateAt(now) != HostAbsenceState.GRACE)
                .ifPresent(absence -> live.hostBack(sessionId));
    }

    private void leaveIf(LiveViewer.Host host, long sessionId, BooleanSupplier lastWatcherStopped) {
        synchronized (turnOf(sessionId)) {
            if (lastWatcherStopped.getAsBoolean()) {
                presence.hostLeft(sessionId, host.hostId(), clock.instant());
            }
        }
    }

    private Object turnOf(long sessionId) {
        return turns[(int) Math.floorMod(sessionId, (long) TURNS)];
    }

    private static void requireHost(LiveViewer.Host host) {
        if (host == null) {
            throw new IllegalArgumentException("Host must not be null");
        }
    }

    private static void requireId(String id) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("Connection and subscription IDs must be given");
        }
    }
}
