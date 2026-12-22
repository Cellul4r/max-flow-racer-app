package io.github.cellul4r.max_flow_racer.livesession.application.round;

import static io.github.cellul4r.max_flow_racer.livesession.application.support.LiveSessionUseCaseFixtures.HOST;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.LiveSessionUseCaseFixtures.NOW;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.LiveSessionUseCaseFixtures.clock;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.LobbyUseCaseFixtures.launch;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import io.github.cellul4r.max_flow_racer.livesession.application.player.JoinSessionUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.results.RoundResultsView;
import io.github.cellul4r.max_flow_racer.livesession.application.round.CloseDueRoundsUseCase.ClosedRounds;
import io.github.cellul4r.max_flow_racer.livesession.application.support.InMemoryEndedRounds;
import io.github.cellul4r.max_flow_racer.livesession.application.support.InMemoryGameSessionRepository;
import io.github.cellul4r.max_flow_racer.livesession.application.support.InMemoryParticipantRepository;
import io.github.cellul4r.max_flow_racer.livesession.application.support.InMemoryRoundEndings;
import io.github.cellul4r.max_flow_racer.livesession.application.support.RecordingLiveUpdates;
import io.github.cellul4r.max_flow_racer.livesession.application.support.ScriptedAvatarPicker;
import io.github.cellul4r.max_flow_racer.livesession.application.support.ScriptedSeatTokenGenerator;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.GameSession;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.SessionState;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundEndReason;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundEnding;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundState;

/**
 * One tick of the deadline job, against in-memory sessions that ask the same
 * domain rules as the database adapter. Round 1 of every game runs 5 minutes
 * after a 5-second countdown.
 */
class CloseDueRoundsUseCaseTest {
    private final InMemoryGameSessionRepository sessions = new InMemoryGameSessionRepository();
    private final InMemoryParticipantRepository participants = new InMemoryParticipantRepository(sessions);
    private final JoinSessionUseCase join = new JoinSessionUseCase(participants, participants,
            new ScriptedSeatTokenGenerator(), new ScriptedAvatarPicker(), clock(), new RecordingLiveUpdates());
    private final InMemoryRoundEndings endings = new InMemoryRoundEndings(sessions);
    private final RecordingLiveUpdates live = new RecordingLiveUpdates();
    private final RoundEndAnnouncer announcer = new RoundEndAnnouncer(new InMemoryEndedRounds(sessions), participants,
            live);

    @Test
    void endsEveryRoundPastItsDeadlineAsTimeUpAtTheDeadline() {
        GameSession first = runningGame("111111", NOW);
        GameSession second = runningGame("222222", NOW.plusSeconds(30));
        Instant tick = NOW.plusSeconds(400);

        assertEquals(new ClosedRounds(2, 0, 0), tickAt(tick));

        assertTimeUp(first.id(), NOW.plusSeconds(305));
        assertTimeUp(second.id(), NOW.plusSeconds(335));
    }

    /** A restart does not matter: deadlines are stored, so a round long overdue still closes on the first tick. */
    @Test
    void aRoundThatRanOutLongAgoClosesAtItsOwnDeadline() {
        GameSession game = runningGame("111111", NOW);

        tickAt(NOW.plusSeconds(86_400));

        assertTimeUp(game.id(), NOW.plusSeconds(305));
    }

    @Test
    void roundsStillOpenOrCountingDownKeepRunning() {
        GameSession open = runningGame("111111", NOW);
        GameSession countingDown = runningGame("222222", NOW.plusSeconds(302));

        assertEquals(new ClosedRounds(0, 0, 1), tickAt(NOW.plusSeconds(304)));

        assertEquals(SessionState.IN_ROUND, stored(open.id()).state());
        assertEquals(RoundState.ACTIVE, stored(open.id()).rounds().get(0).state());
        assertEquals(RoundState.COUNTDOWN, stored(countingDown.id()).rounds().get(0).state());
    }

    @Test
    void theDeadlineItselfIsAlreadyTooLate() {
        GameSession game = runningGame("111111", NOW);

        assertEquals(new ClosedRounds(1, 0, 0), tickAt(NOW.plusSeconds(305)));

        assertTimeUp(game.id(), NOW.plusSeconds(305));
    }

    @Test
    void aRoundThatCannotBeClosedDoesNotHoldUpTheOthers() {
        GameSession broken = runningGame("111111", NOW);
        GameSession fine = runningGame("222222", NOW);
        endings.failToEnd(broken.id(), 1);

        assertEquals(new ClosedRounds(1, 1, 1), tickAt(NOW.plusSeconds(400)));

        assertEquals(SessionState.IN_ROUND, stored(broken.id()).state());
        assertEquals(RoundState.ACTIVE, stored(broken.id()).rounds().get(0).state(), "still caught up");
        assertTimeUp(fine.id(), NOW.plusSeconds(305));
    }

    /** LS-6c: each round the job ends is announced as TIME_UP; one it could not end is not. */
    @Test
    void eachRoundTheJobEndsIsAnnounced() {
        GameSession broken = runningGame("111111", NOW);
        GameSession fine = runningGame("222222", NOW);
        endings.failToEnd(broken.id(), 1);

        tickAt(NOW.plusSeconds(400));

        assertEquals(1, live.announced().size());
        RoundResultsView results = ((RecordingLiveUpdates.RoundEnded) live.announced().getFirst()).results();
        assertEquals(fine.id(), results.game().id());
        assertEquals(Optional.of(new RoundEnding(NOW.plusSeconds(305), RoundEndReason.TIME_UP)),
                results.round().ending());
    }

    @Test
    void aTickWithNothingDueAnnouncesNothing() {
        runningGame("111111", NOW);

        tickAt(NOW.plusSeconds(20));

        assertEquals(List.of(), live.announced());
    }

    @Test
    void aTickWithNothingDueChangesNothing() {
        GameSession game = runningGame("111111", NOW);
        tickAt(NOW.plusSeconds(10));
        GameSession before = stored(game.id());

        assertEquals(new ClosedRounds(0, 0, 0), tickAt(NOW.plusSeconds(20)));

        assertEquals(before, stored(game.id()));
    }

    @Test
    void rejectsMissingDependencies() {
        assertThrows(IllegalArgumentException.class,
                () -> new CloseDueRoundsUseCase(null, endings, clock(), announcer));
        assertThrows(IllegalArgumentException.class,
                () -> new CloseDueRoundsUseCase(endings, null, clock(), announcer));
        assertThrows(IllegalArgumentException.class,
                () -> new CloseDueRoundsUseCase(endings, endings, null, announcer));
        assertThrows(IllegalArgumentException.class,
                () -> new CloseDueRoundsUseCase(endings, endings, clock(), null));
    }

    /** A game with one player whose round 1 the host starts at {@code at}. */
    private GameSession runningGame(String pin, Instant at) {
        GameSession game = launch(sessions, pin);
        join.execute(pin, "Alex", Optional.empty());
        return new StartRoundUseCase(sessions, Clock.fixed(at, ZoneOffset.UTC), new RecordingLiveUpdates()).execute(HOST, game.id(), 1);
    }

    private ClosedRounds tickAt(Instant at) {
        return new CloseDueRoundsUseCase(endings, endings, Clock.fixed(at, ZoneOffset.UTC), announcer).execute();
    }

    private GameSession stored(long id) {
        return sessions.byId(id).orElseThrow();
    }

    private void assertTimeUp(long id, Instant deadline) {
        GameSession game = stored(id);
        assertEquals(SessionState.BETWEEN_ROUNDS, game.state());
        assertEquals(Optional.of(new RoundEnding(deadline, RoundEndReason.TIME_UP)), game.rounds().get(0).ending());
    }
}
