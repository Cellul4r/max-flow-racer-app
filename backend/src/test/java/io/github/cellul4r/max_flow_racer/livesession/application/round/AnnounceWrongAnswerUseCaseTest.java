package io.github.cellul4r.max_flow_racer.livesession.application.round;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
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

/**
 * WEB-11a: a wrong final answer changes nothing in the game, but the host's
 * board is announced again, because the player's line counts it.
 */
class AnnounceWrongAnswerUseCaseTest {
    private static final long ROUND_ID = 77;

    private final ResultsGame race = new ResultsGame();
    private final InMemoryRoundEndings endings = new InMemoryRoundEndings(race.sessions);
    private final RecordingLiveUpdates live = new RecordingLiveUpdates();
    private final ScoreboardAnnouncer scoreboard = new ScoreboardAnnouncer(race.endedRounds, race.participants, live);
    private final AnnounceWrongAnswerUseCase useCase = new AnnounceWrongAnswerUseCase(endings, scoreboard);

    @BeforeEach
    void startRoundOne() {
        race.start(1);
        endings.identify(ROUND_ID, race.game.id(), 1);
    }

    @Test
    void announcesTheRoundsBoardAndLeavesTheRoundRunning() {
        useCase.execute(ROUND_ID);

        assertEquals(1, live.announced().size());
        RecordingLiveUpdates.ScoreboardChanged board = assertInstanceOf(RecordingLiveUpdates.ScoreboardChanged.class,
                live.announced().getFirst());
        assertEquals(1, board.board().round().roundNumber());
        assertEquals(SessionState.IN_ROUND, race.current().state());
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
        assertThrows(IllegalArgumentException.class, () -> new AnnounceWrongAnswerUseCase(null, scoreboard));
        assertThrows(IllegalArgumentException.class, () -> new AnnounceWrongAnswerUseCase(endings, null));
    }
}
