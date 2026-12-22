package io.github.cellul4r.max_flow_racer.livesession.application;

import static io.github.cellul4r.max_flow_racer.livesession.application.LiveSessionUseCaseFixtures.CONFIGURATION;
import static io.github.cellul4r.max_flow_racer.livesession.application.LiveSessionUseCaseFixtures.HOST;
import static io.github.cellul4r.max_flow_racer.livesession.application.LiveSessionUseCaseFixtures.NOW;
import static io.github.cellul4r.max_flow_racer.livesession.application.LiveSessionUseCaseFixtures.OTHER_HOST;
import static io.github.cellul4r.max_flow_racer.livesession.application.LiveSessionUseCaseFixtures.configuration;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.github.cellul4r.max_flow_racer.livesession.application.RecordingLiveUpdates.HostBack;
import io.github.cellul4r.max_flow_racer.livesession.domain.GameSession;
import io.github.cellul4r.max_flow_racer.livesession.domain.HostAbsence;
import io.github.cellul4r.max_flow_racer.livesession.domain.JoinCode;
import io.github.cellul4r.max_flow_racer.livesession.domain.NewGameSession;
import io.github.cellul4r.max_flow_racer.livesession.domain.SessionState;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.live.InMemoryHostWatchers;

/**
 * LS-7c: a host is present for a game while one of their connections watches
 * its host channel (owner, 2026-12-22). Their last watcher leaving records
 * when they left (FR-104); watching again ends the absence (FR-105) and tells
 * players only if they had been told to wait, after the 2-minute grace.
 */
class TrackHostPresenceUseCaseTest {
    private static final LiveViewer.Host HOST_VIEWER = new LiveViewer.Host(HOST);
    private static final Instant LEFT = NOW.plusSeconds(60);

    private final InMemoryHostWatchers watchers = new InMemoryHostWatchers();
    private final InMemoryGameSessionRepository sessions = new InMemoryGameSessionRepository();
    private final RecordingLiveUpdates live = new RecordingLiveUpdates();
    private GameSession game;

    @BeforeEach
    void launchAGame() {
        game = sessions.createIfJoinCodeFree(
                NewGameSession.launch(configuration(CONFIGURATION, HOST), new JoinCode("482915"), NOW)).orElseThrow();
    }

    @Test
    void theHostsLastWatcherLeavingRecordsWhenTheyLeft() {
        track(NOW).watching(HOST_VIEWER, game.id(), "tab-1", "sub-0");

        track(LEFT).stoppedWatching(HOST_VIEWER, "tab-1", "sub-0");

        assertEquals(HostAbsence.since(LEFT), stored().hostAbsence());
        assertEquals(List.of(), live.announced(), "players hear nothing during the grace");
    }

    @Test
    void aClosingConnectionLeavesEveryGameItWatched() {
        GameSession other = sessions.createIfJoinCodeFree(
                NewGameSession.launch(configuration(CONFIGURATION, HOST), new JoinCode("777777"), NOW)).orElseThrow();
        track(NOW).watching(HOST_VIEWER, game.id(), "tab-1", "sub-0");
        track(NOW).watching(HOST_VIEWER, other.id(), "tab-1", "sub-1");

        track(LEFT).disconnected(HOST_VIEWER, "tab-1");

        assertEquals(HostAbsence.since(LEFT), stored().hostAbsence());
        assertEquals(HostAbsence.since(LEFT), sessions.byId(other.id()).orElseThrow().hostAbsence());
    }

    @Test
    void aSecondTabKeepsTheHostPresent() {
        track(NOW).watching(HOST_VIEWER, game.id(), "tab-1", "sub-0");
        track(NOW).watching(HOST_VIEWER, game.id(), "tab-2", "sub-0");

        track(LEFT).disconnected(HOST_VIEWER, "tab-1");

        assertEquals(HostAbsence.none(), stored().hostAbsence());
    }

    @Test
    void returningDuringTheGraceEndsTheAbsenceWithoutTellingPlayers() {
        sessions.hostLeft(game.id(), HOST, LEFT);

        track(LEFT.plus(HostAbsence.GRACE).minusNanos(1)).watching(HOST_VIEWER, game.id(), "tab-1", "sub-0");

        assertEquals(HostAbsence.none(), stored().hostAbsence());
        assertEquals(List.of(), live.announced());
    }

    @Test
    void returningAfterTheGraceTellsPlayersTheHostIsBack() {
        sessions.hostLeft(game.id(), HOST, LEFT);

        track(LEFT.plus(HostAbsence.GRACE)).watching(HOST_VIEWER, game.id(), "tab-1", "sub-0");

        assertEquals(HostAbsence.none(), stored().hostAbsence());
        assertEquals(List.of(new HostBack(game.id())), live.announced());
    }

    @Test
    void returningWhenTheGameIsDueToCloseStillTellsPlayers() {
        sessions.hostLeft(game.id(), HOST, LEFT);

        track(LEFT.plus(Duration.ofMinutes(30))).watching(HOST_VIEWER, game.id(), "tab-1", "sub-0");

        assertEquals(List.of(new HostBack(game.id())), live.announced());
    }

    @Test
    void aSecondWatcherNeitherReturnsNorAnnouncesAgain() {
        track(NOW).watching(HOST_VIEWER, game.id(), "tab-1", "sub-0");
        sessions.hostLeft(game.id(), HOST, LEFT);

        track(LEFT.plus(Duration.ofMinutes(3))).watching(HOST_VIEWER, game.id(), "tab-2", "sub-0");

        assertEquals(HostAbsence.since(LEFT), stored().hostAbsence(), "only a game's first watcher ends an absence");
        assertEquals(List.of(), live.announced());
    }

    @Test
    void aFinishedGameStaysFinishedAndUnchanged() {
        sessions.changeState(game.id(), SessionState.FINISHED);
        GameSession finished = stored();
        track(NOW).watching(HOST_VIEWER, game.id(), "tab-1", "sub-0");

        track(LEFT).stoppedWatching(HOST_VIEWER, "tab-1", "sub-0");

        assertEquals(finished.hostAbsence(), stored().hostAbsence());
        assertEquals(SessionState.FINISHED, stored().state());
    }

    @Test
    void anotherHostsWatchingChangesNothingInTheGame() {
        LiveViewer.Host other = new LiveViewer.Host(OTHER_HOST);
        track(NOW).watching(other, game.id(), "tab-1", "sub-0");

        track(LEFT).disconnected(other, "tab-1");

        assertEquals(HostAbsence.none(), stored().hostAbsence());
    }

    @Test
    void stoppingASubscriptionItNeverSawChangesNothing() {
        track(LEFT).stoppedWatching(HOST_VIEWER, "tab-1", "sub-0");
        track(LEFT).disconnected(HOST_VIEWER, "tab-1");

        assertEquals(HostAbsence.none(), stored().hostAbsence());
    }

    @Test
    void refusesMissingInputs() {
        TrackHostPresenceUseCase track = track(NOW);

        assertThrows(IllegalArgumentException.class, () -> track.watching(null, game.id(), "tab-1", "sub-0"));
        assertThrows(IllegalArgumentException.class, () -> track.watching(HOST_VIEWER, game.id(), " ", "sub-0"));
        assertThrows(IllegalArgumentException.class, () -> track.watching(HOST_VIEWER, game.id(), "tab-1", null));
        assertThrows(IllegalArgumentException.class, () -> track.stoppedWatching(HOST_VIEWER, null, "sub-0"));
        assertThrows(IllegalArgumentException.class, () -> track.disconnected(null, "tab-1"));
        assertThrows(IllegalArgumentException.class,
                () -> new TrackHostPresenceUseCase(null, sessions, live, Clock.systemUTC()));
    }

    private TrackHostPresenceUseCase track(Instant at) {
        return new TrackHostPresenceUseCase(watchers, sessions, live, Clock.fixed(at, ZoneOffset.UTC));
    }

    private GameSession stored() {
        return sessions.byId(game.id()).orElseThrow();
    }
}
