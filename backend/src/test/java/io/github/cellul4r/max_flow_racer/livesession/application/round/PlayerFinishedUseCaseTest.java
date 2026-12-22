package io.github.cellul4r.max_flow_racer.livesession.application.round;

import static io.github.cellul4r.max_flow_racer.livesession.application.support.LiveSessionUseCaseFixtures.clock;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.ResultsGame.GO;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.ResultsGame.finished;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Clock;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.cellul4r.max_flow_racer.livesession.application.results.ScoreboardAnnouncer;
import io.github.cellul4r.max_flow_racer.livesession.application.support.InMemoryRoundEndings;
import io.github.cellul4r.max_flow_racer.livesession.application.support.RecordingLiveUpdates;
import io.github.cellul4r.max_flow_racer.livesession.application.support.ResultsGame;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.SessionState;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundEndReason;

/**
 * LS-6d: what follows a player's verified finish. The host's board is
 * announced first, then the round ends as ALL_FINISHED if that was the last
 * player still racing (FR-044, FR-081).
 */
class PlayerFinishedUseCaseTest {
    private static final long ROUND_ID = 77;

    private final ResultsGame race = new ResultsGame();
    private final InMemoryRoundEndings endings = new InMemoryRoundEndings(race.sessions);
    private final RecordingLiveUpdates live = new RecordingLiveUpdates();
    private final PlayerFinishedUseCase useCase = new PlayerFinishedUseCase(endings,
            new ScoreboardAnnouncer(race.endedRounds, race.participants, live),
            new EndRoundIfAllFinishedUseCase(endings, Clock.fixed(GO.plusSeconds(90), ZoneOffset.UTC),
                    new RoundEndAnnouncer(race.endedRounds, race.participants, live)));

    @BeforeEach
    void startRoundOne() {
        race.start(1);
        endings.identify(ROUND_ID, race.game.id(), 1);
    }

    @Test
    void aFinishWhileOthersRaceAnnouncesTheBoardAndKeepsTheRoundRunning() {
        race.endedRounds.attempts(1, finished(race.ana, 60, 0));

        useCase.execute(ROUND_ID);

        assertEquals(1, live.announced().size());
        RecordingLiveUpdates.ScoreboardChanged board = assertInstanceOf(RecordingLiveUpdates.ScoreboardChanged.class,
                live.announced().getFirst());
        assertEquals(race.ana.id(), board.board().board().rows().getFirst().participantId());
        assertEquals(SessionState.IN_ROUND, race.current().state());
    }

    @Test
    void theLastFinishAnnouncesTheBoardThenTheRoundsEnd() {
        race.endedRounds.attempts(1, finished(race.ana, 60, 0), finished(race.ben, 70, 0),
                finished(race.cam, 80, 0));
        endings.everyoneFinished(ROUND_ID);

        useCase.execute(ROUND_ID);

        List<Object> announced = live.announced();
        assertEquals(2, announced.size());
        assertInstanceOf(RecordingLiveUpdates.ScoreboardChanged.class, announced.get(0));
        RecordingLiveUpdates.RoundEnded ended = assertInstanceOf(RecordingLiveUpdates.RoundEnded.class,
                announced.get(1));
        assertEquals(RoundEndReason.ALL_FINISHED, ended.results().round().ending().orElseThrow().reason());
        assertEquals(SessionState.BETWEEN_ROUNDS, race.current().state());
    }

    @Test
    void aRoundNoOneKnowsAnnouncesNothing() {
        useCase.execute(ROUND_ID + 1);

        assertEquals(List.of(), live.announced());
    }

    @ParameterizedTest
    @ValueSource(longs = { 0, -1 })
    void rejectsAnInvalidRoundId(long invalid) {
        assertThrows(IllegalArgumentException.class, () -> useCase.execute(invalid));
    }

    @Test
    void rejectsMissingDependencies() {
        ScoreboardAnnouncer scoreboard = new ScoreboardAnnouncer(race.endedRounds, race.participants, live);
        EndRoundIfAllFinishedUseCase endRound = new EndRoundIfAllFinishedUseCase(endings, clock(),
                new RoundEndAnnouncer(race.endedRounds, race.participants, live));
        assertThrows(IllegalArgumentException.class, () -> new PlayerFinishedUseCase(null, scoreboard, endRound));
        assertThrows(IllegalArgumentException.class, () -> new PlayerFinishedUseCase(endings, null, endRound));
        assertThrows(IllegalArgumentException.class, () -> new PlayerFinishedUseCase(endings, scoreboard, null));
    }
}
