package io.github.cellul4r.max_flow_racer.livesession.application.round;

import static io.github.cellul4r.max_flow_racer.livesession.application.support.LiveSessionUseCaseFixtures.HOST;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.LiveSessionUseCaseFixtures.NOW;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.LiveSessionUseCaseFixtures.OTHER_HOST;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.LiveSessionUseCaseFixtures.clock;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.LobbyUseCaseFixtures.PIN;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.LobbyUseCaseFixtures.launch;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.cellul4r.max_flow_racer.livesession.application.error.game.GameSessionNotFoundException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.game.InvalidSessionRequestException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.round.RoundControlRefusedException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.round.RoundNotFoundException;
import io.github.cellul4r.max_flow_racer.livesession.application.player.JoinSessionUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.results.GameResultsView;
import io.github.cellul4r.max_flow_racer.livesession.application.results.RoundResultsView;
import io.github.cellul4r.max_flow_racer.livesession.application.support.InMemoryEndedRounds;
import io.github.cellul4r.max_flow_racer.livesession.application.support.InMemoryGameSessionRepository;
import io.github.cellul4r.max_flow_racer.livesession.application.support.InMemoryParticipantRepository;
import io.github.cellul4r.max_flow_racer.livesession.application.support.InMemoryRoundEndings;
import io.github.cellul4r.max_flow_racer.livesession.application.support.RecordingLiveUpdates;
import io.github.cellul4r.max_flow_racer.livesession.application.support.ScriptedAvatarPicker;
import io.github.cellul4r.max_flow_racer.livesession.application.support.ScriptedSeatTokenGenerator;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.GameSession;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.SessionState;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundControlRefusal;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundEndReason;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundEnding;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundState;

/**
 * The host's end button, against in-memory sessions that ask the same domain
 * rules as the database adapter. Round 1 runs 5 minutes and round 2 runs 10,
 * each after a 5-second countdown from the moment it starts.
 */
class EndRoundByHostUseCaseTest {
    /** Round 1 opens here, 5 seconds after it starts at NOW. */
    private static final Instant GO = NOW.plusSeconds(5);

    private final InMemoryGameSessionRepository sessions = new InMemoryGameSessionRepository();
    private final InMemoryParticipantRepository participants = new InMemoryParticipantRepository(sessions);
    private final JoinSessionUseCase join = new JoinSessionUseCase(participants, participants,
            new ScriptedSeatTokenGenerator(), new ScriptedAvatarPicker(), clock(), new RecordingLiveUpdates());
    private final InMemoryRoundEndings endings = new InMemoryRoundEndings(sessions);
    private final RecordingLiveUpdates live = new RecordingLiveUpdates();
    private final RoundEndAnnouncer announcer = new RoundEndAnnouncer(new InMemoryEndedRounds(sessions), participants,
            live);
    private final GameSession game = launch(sessions, PIN);
    private boolean joined;

    @Test
    void endsTheRunningRoundAtTheClockTimeAndWaitsForTheNextOne() {
        startRound(1, NOW);

        GameSession ended = endAt(GO.plusSeconds(60), 1);

        assertEquals(SessionState.BETWEEN_ROUNDS, ended.state());
        assertEquals(RoundState.ENDED, ended.rounds().get(0).state());
        assertEquals(Optional.of(new RoundEnding(GO.plusSeconds(60), RoundEndReason.HOST)),
                ended.rounds().get(0).ending());
        assertEquals(RoundState.PENDING, ended.rounds().get(1).state());
        assertEquals(Optional.of(ended), sessions.byId(game.id()));
    }

    /** LS-6c: everyone hears the round end, with its results. */
    @Test
    void theEndedRoundIsAnnouncedWithItsResults() {
        startRound(1, NOW);

        endAt(GO.plusSeconds(60), 1);

        RoundResultsView results = onlyRoundEnded();
        assertEquals(1, results.round().roundNumber());
        assertEquals(Optional.of(new RoundEnding(GO.plusSeconds(60), RoundEndReason.HOST)), results.round().ending());
        assertEquals(1, results.results().rows().size());
        assertEquals(Optional.empty(), results.me());
    }

    @Test
    void endingTheLastRoundAlsoAnnouncesTheFinalResults() {
        startRound(1, NOW);
        endAt(GO.plusSeconds(60), 1);
        startRound(2, GO.plusSeconds(120));

        endAt(GO.plusSeconds(180), 2);

        List<Object> announced = live.announced();
        assertEquals(3, announced.size());
        assertEquals(2, ((RecordingLiveUpdates.RoundEnded) announced.get(1)).results().round().roundNumber());
        GameResultsView last = ((RecordingLiveUpdates.GameFinished) announced.get(2)).results();
        assertEquals(SessionState.FINISHED, last.game().state());
        assertEquals(2, last.rounds().size());
    }

    @Test
    void aRefusedEndIsNotAnnounced() {
        startRound(1, NOW);

        assertThrows(GameSessionNotFoundException.class, () -> useCaseAt(GO).execute(OTHER_HOST, game.id(), 1));
        assertThrows(RoundControlRefusedException.class, () -> useCaseAt(GO).execute(HOST, game.id(), 2));

        assertEquals(List.of(), live.announced());
    }

    @Test
    void theHostMayEndARoundDuringItsCountdown() {
        startRound(1, NOW);

        GameSession ended = endAt(NOW.plusSeconds(2), 1);

        assertEquals(Optional.of(new RoundEnding(NOW.plusSeconds(2), RoundEndReason.HOST)),
                ended.rounds().get(0).ending());
    }

    @Test
    void endingTheLastRoundFinishesTheGame() {
        startRound(1, NOW);
        endAt(GO.plusSeconds(60), 1);
        startRound(2, GO.plusSeconds(120));

        GameSession finished = endAt(GO.plusSeconds(180), 2);

        assertEquals(SessionState.FINISHED, finished.state());
        assertEquals(Optional.of(GO.plusSeconds(180)), finished.endedAt());
    }

    /** The round was already over when the host pressed the button, so time ran out first. */
    @Test
    void anEndAfterTheDeadlineCountsAsTimeUpAtTheDeadline() {
        startRound(1, NOW);

        GameSession ended = endAt(GO.plusSeconds(400), 1);

        assertEquals(Optional.of(new RoundEnding(GO.plusSeconds(300), RoundEndReason.TIME_UP)),
                ended.rounds().get(0).ending());
    }

    @Test
    void aRoundThatHasNotStartedCannotEnd() {
        assertRefused(RoundControlRefusal.ROUND_NOT_STARTED, "That round hasn't started yet.", 1);
    }

    @Test
    void aRoundEndsOnlyOnce() {
        startRound(1, NOW);
        endAt(GO.plusSeconds(60), 1);

        assertRefused(RoundControlRefusal.ROUND_ALREADY_ENDED, "That round has already ended.", 1);
    }

    @Test
    void aRoundTheGameDoesNotHaveIsNotFound() {
        var error = assertThrows(RoundNotFoundException.class, () -> useCaseAt(NOW).execute(HOST, game.id(), 3));

        assertEquals("This game has no round with that number.", error.getMessage());
    }

    @Test
    void anotherHostsOrAMissingGameIsNotFound() {
        startRound(1, NOW);
        GameSession running = sessions.byId(game.id()).orElseThrow();

        assertThrows(GameSessionNotFoundException.class, () -> useCaseAt(GO).execute(OTHER_HOST, game.id(), 1));
        assertThrows(GameSessionNotFoundException.class, () -> useCaseAt(GO).execute(HOST, game.id() + 1, 1));
        assertEquals(Optional.of(running), sessions.byId(game.id()));
    }

    @ParameterizedTest
    @ValueSource(ints = { 0, -1 })
    void rejectsInvalidIdsAndRoundNumbers(int invalid) {
        EndRoundByHostUseCase useCase = useCaseAt(NOW);

        assertThrows(InvalidSessionRequestException.class, () -> useCase.execute(invalid, game.id(), 1));
        assertThrows(InvalidSessionRequestException.class, () -> useCase.execute(HOST, invalid, 1));
        var round = assertThrows(InvalidSessionRequestException.class, () -> useCase.execute(HOST, game.id(), invalid));
        assertEquals("Round number must be positive", round.getMessage());
    }

    @Test
    void rejectsMissingDependencies() {
        assertThrows(IllegalArgumentException.class, () -> new EndRoundByHostUseCase(null, clock(), announcer));
        assertThrows(IllegalArgumentException.class, () -> new EndRoundByHostUseCase(endings, null, announcer));
        assertThrows(IllegalArgumentException.class, () -> new EndRoundByHostUseCase(endings, clock(), null));
    }

    /** Someone joins, then the host starts the round at {@code at}. */
    private void startRound(int roundNumber, Instant at) {
        if (!joined) {
            join.execute(PIN, "Alex", Optional.empty());
            joined = true;
        }
        new StartRoundUseCase(sessions, Clock.fixed(at, ZoneOffset.UTC), new RecordingLiveUpdates()).execute(HOST, game.id(), roundNumber);
    }

    private GameSession endAt(Instant at, int roundNumber) {
        return useCaseAt(at).execute(HOST, game.id(), roundNumber);
    }

    private EndRoundByHostUseCase useCaseAt(Instant at) {
        return new EndRoundByHostUseCase(endings, Clock.fixed(at, ZoneOffset.UTC), announcer);
    }

    private RoundResultsView onlyRoundEnded() {
        assertEquals(1, live.announced().size());
        return ((RecordingLiveUpdates.RoundEnded) live.announced().getFirst()).results();
    }

    /** The end is refused with the reason's sentence, and the stored game is unchanged. */
    private void assertRefused(RoundControlRefusal reason, String message, int roundNumber) {
        GameSession before = sessions.byId(game.id()).orElseThrow();

        var error = assertThrows(RoundControlRefusedException.class,
                () -> useCaseAt(GO.plusSeconds(200)).execute(HOST, game.id(), roundNumber));

        assertEquals(reason, error.reason());
        assertEquals(message, error.getMessage());
        assertEquals(Optional.of(before), sessions.byId(game.id()));
    }
}
