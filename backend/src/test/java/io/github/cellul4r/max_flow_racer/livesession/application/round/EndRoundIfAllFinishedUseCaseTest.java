package io.github.cellul4r.max_flow_racer.livesession.application.round;

import static io.github.cellul4r.max_flow_racer.livesession.application.support.LiveSessionUseCaseFixtures.HOST;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.LiveSessionUseCaseFixtures.NOW;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.LiveSessionUseCaseFixtures.clock;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.LobbyUseCaseFixtures.PIN;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.LobbyUseCaseFixtures.launch;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.AttemptStatus;
import io.github.cellul4r.max_flow_racer.livesession.application.player.JoinSessionUseCase;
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
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Participant;
import io.github.cellul4r.max_flow_racer.livesession.domain.results.AttemptSummary;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundEndReason;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundEnding;

/**
 * The last verified finish ends the round, against in-memory sessions; which
 * players have finished is decided by the JPA adapter and tested there.
 */
class EndRoundIfAllFinishedUseCaseTest {
    private static final long ROUND_ID = 77;
    private static final Instant GO = NOW.plusSeconds(5);

    private final InMemoryGameSessionRepository sessions = new InMemoryGameSessionRepository();
    private final InMemoryParticipantRepository participants = new InMemoryParticipantRepository(sessions);
    private final InMemoryRoundEndings endings = new InMemoryRoundEndings(sessions);
    private final InMemoryEndedRounds endedRounds = new InMemoryEndedRounds(sessions);
    private final RecordingLiveUpdates live = new RecordingLiveUpdates();
    private final RoundEndAnnouncer announcer = new RoundEndAnnouncer(endedRounds, participants, live);
    private final GameSession game = launch(sessions, PIN);
    private Participant alex;

    @BeforeEach
    void startRoundOne() {
        alex = new JoinSessionUseCase(participants, participants, new ScriptedSeatTokenGenerator(),
                new ScriptedAvatarPicker(), clock(), new RecordingLiveUpdates()).execute(PIN, "Alex", Optional.empty())
                .participant();
        new StartRoundUseCase(sessions, clock(), new RecordingLiveUpdates()).execute(HOST, game.id(), 1);
        endings.identify(ROUND_ID, game.id(), 1);
    }

    @Test
    void theLastFinishEndsTheRoundAtTheClockTime() {
        endings.everyoneFinished(ROUND_ID);

        assertTrue(useCaseAt(GO.plusSeconds(90)).execute(ROUND_ID));

        GameSession ended = sessions.byId(game.id()).orElseThrow();
        assertEquals(SessionState.BETWEEN_ROUNDS, ended.state());
        assertEquals(Optional.of(new RoundEnding(GO.plusSeconds(90), RoundEndReason.ALL_FINISHED)),
                ended.rounds().get(0).ending());
    }

    /** LS-6c: the round's end is announced with its results, all of them finishers. */
    @Test
    void theLastFinishIsAnnouncedAsAllFinished() {
        endings.everyoneFinished(ROUND_ID);
        endedRounds.attempts(1, new AttemptSummary(alex.id(), AttemptStatus.VERIFIED_FINISHED, 0,
                Optional.of(GO.plusSeconds(80))));

        useCaseAt(GO.plusSeconds(90)).execute(ROUND_ID);

        assertEquals(1, live.announced().size());
        RoundResultsView results = ((RecordingLiveUpdates.RoundEnded) live.announced().getFirst()).results();
        assertEquals(Optional.of(new RoundEnding(GO.plusSeconds(90), RoundEndReason.ALL_FINISHED)),
                results.round().ending());
        assertEquals(AttemptStatus.VERIFIED_FINISHED, results.results().rows().getFirst().status());
    }

    @Test
    void nothingIsAnnouncedWhileSomeoneIsStillRacingOrOnceTheRoundHasEnded() {
        assertFalse(useCaseAt(GO.plusSeconds(90)).execute(ROUND_ID));
        assertEquals(List.of(), live.announced());

        endings.everyoneFinished(ROUND_ID);
        endedRounds.attempts(1, new AttemptSummary(alex.id(), AttemptStatus.VERIFIED_FINISHED, 0,
                Optional.of(GO.plusSeconds(80))));
        useCaseAt(GO.plusSeconds(90)).execute(ROUND_ID);
        useCaseAt(GO.plusSeconds(91)).execute(ROUND_ID);

        assertEquals(1, live.announced().size());
    }

    @Test
    void someoneStillRacingKeepsTheRoundRunning() {
        GameSession running = sessions.byId(game.id()).orElseThrow();

        assertFalse(useCaseAt(GO.plusSeconds(90)).execute(ROUND_ID));

        assertEquals(Optional.of(running), sessions.byId(game.id()));
    }

    @Test
    void aRoundThatHasEndedIsNotEndedAgain() {
        endings.everyoneFinished(ROUND_ID);
        useCaseAt(GO.plusSeconds(90)).execute(ROUND_ID);
        GameSession ended = sessions.byId(game.id()).orElseThrow();

        assertFalse(useCaseAt(GO.plusSeconds(91)).execute(ROUND_ID));

        assertEquals(Optional.of(ended), sessions.byId(game.id()));
    }

    @ParameterizedTest
    @ValueSource(longs = { 0, -1 })
    void rejectsAnInvalidRoundId(long invalid) {
        assertThrows(IllegalArgumentException.class, () -> useCaseAt(GO).execute(invalid));
    }

    @Test
    void rejectsMissingDependencies() {
        assertThrows(IllegalArgumentException.class, () -> new EndRoundIfAllFinishedUseCase(null, clock(), announcer));
        assertThrows(IllegalArgumentException.class, () -> new EndRoundIfAllFinishedUseCase(endings, null, announcer));
        assertThrows(IllegalArgumentException.class, () -> new EndRoundIfAllFinishedUseCase(endings, clock(), null));
    }

    private EndRoundIfAllFinishedUseCase useCaseAt(Instant at) {
        return new EndRoundIfAllFinishedUseCase(endings, Clock.fixed(at, ZoneOffset.UTC), announcer);
    }
}
