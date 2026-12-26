package io.github.cellul4r.max_flow_racer.gameplay.application;

import static io.github.cellul4r.max_flow_racer.gameplay.application.AttemptUseCaseFixtures.*;
import static io.github.cellul4r.max_flow_racer.gameplay.domain.GameplayFixtures.*;
import static org.junit.jupiter.api.Assertions.*;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameMode;
import io.github.cellul4r.max_flow_racer.gameplay.application.FakeActiveRoundGateway.Question;
import io.github.cellul4r.max_flow_racer.gameplay.application.exception.AttemptNotFoundException;
import io.github.cellul4r.max_flow_racer.gameplay.application.exception.InvalidAttemptRequestException;
import io.github.cellul4r.max_flow_racer.gameplay.application.exception.RoundNotStartedException;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.AttemptReply;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.AttemptStatus;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.PlayerAttempt;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.SubmitFinalAnswer;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.UndoAugmentation;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.history.HistoryEntry;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.history.StepId;
import io.github.cellul4r.max_flow_racer.gameplay.domain.finalanswer.FinalAnswer;
import io.github.cellul4r.max_flow_racer.gameplay.domain.move.AugmentationMove;
import io.github.cellul4r.max_flow_racer.gameplay.domain.move.PlayerSnapshot;

/**
 * LS-5e: after a refresh or "Reload to continue", the player gets back their
 * exact position (NFR-009, FR-103), but not before the round has started.
 */
class GetPlayerAttemptUseCaseTest {
    private final InMemoryPlayerAttemptRepository attempts = new InMemoryPlayerAttemptRepository();
    private final InMemoryRoundProblems roundProblems = roundIn(GameMode.CHALLENGE);
    private final FakeActiveRoundGateway rounds = new FakeActiveRoundGateway();
    private final FakeRoundPenaltiesGateway penalties = new FakeRoundPenaltiesGateway();
    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    private final GetPlayerAttemptUseCase useCase = new GetPlayerAttemptUseCase(attempts, roundProblems, rounds,
            penalties, clock);

    @Test
    void beforeTheFirstActionShowsTheRoundsStartingStateAndStoresNothing() {
        PlayerAttemptView view = useCase.execute(PARTICIPANT, ROUND);

        assertEquals(new PlayerAttemptView(0, AttemptStatus.SOLVING, GameMode.CHALLENGE, network(),
                Optional.empty(), PlayerSnapshot.initial(network()), List.of(), 0,
                Optional.empty(), false), view);
        assertEquals(Optional.empty(), attempts.stored(KEY), "reading starts nothing in storage");
        assertEquals(0, attempts.saves());
    }

    @Test
    void showsTheSavedAttemptAfterMovesAndAnUndo() {
        PlayerAttempt attempt = store(played(GameMode.CHALLENGE, A, B));
        AttemptReply lastReply = attempt.undo(new UndoAugmentation(newId(), 2));

        PlayerAttemptView view = useCase.execute(PARTICIPANT, ROUND);

        assertEquals(lastReply.revision(), view.revision());
        assertEquals(lastReply.head(), view.head());
        assertEquals(lastReply.snapshot(), view.snapshot());
        assertEquals(List.of(
                new HistoryEntry(1, new StepId(1), A, true, false),
                new HistoryEntry(2, new StepId(2), B, false, true)), view.history(),
                "the undone move stays visible so it can be redone");
        assertEquals(network(), view.network(), "the graph the browser draws");
        assertEquals(0, roundProblems.lookups(), "a saved attempt needs no fresh start");
        assertEquals(0, attempts.saves());
    }

    @Test
    void showsChallengeValuesExactlyAsEntered() {
        store(played(GameMode.CHALLENGE, C));

        PlayerAttemptView view = useCase.execute(PARTICIPANT, ROUND);

        assertEquals(GameMode.CHALLENGE, view.mode());
        assertEquals(99, view.snapshot().capacityOf(backward(1)), "the wrong value the player typed (FR-071)");
    }

    @Test
    void showsAFinishedAttemptsStatusFinishTimeAndWrongAnswerCount() {
        Instant finish = NOW.minusSeconds(30);
        PlayerAttempt attempt = store(played(GameMode.GUIDED, solution().toArray(AugmentationMove[]::new)));
        attempt.submitFinalAnswer(answer(attempt, WRONG_FLOW), CHECKER, finish.minusSeconds(60));
        attempt.submitFinalAnswer(answer(attempt, RIGHT), CHECKER, finish);

        PlayerAttemptView view = useCase.execute(PARTICIPANT, ROUND);

        assertEquals(AttemptStatus.VERIFIED_FINISHED, view.status());
        assertEquals(Optional.of(finish), view.finishedAt(), "when the answer was accepted, not when it is read");
        assertEquals(1, view.incorrectFinalSubmissions());
        assertEquals(GameMode.GUIDED, view.mode());
        assertEquals(attempt.revision(), view.revision());
    }

    /** WEB-7g: the player learns that they are not finished, and nothing about why (FR-075). */
    @Test
    void anAttemptStillBeingSolvedHasNoFinishTimeAlsoAfterAWrongAnswer() {
        PlayerAttempt attempt = store(played(GameMode.CHALLENGE, C));
        attempt.submitFinalAnswer(answer(attempt, WRONG_FLOW), CHECKER, NOW);

        PlayerAttemptView view = useCase.execute(PARTICIPANT, ROUND);

        assertEquals(AttemptStatus.SOLVING, view.status());
        assertEquals(Optional.empty(), view.finishedAt());
    }

    /** WEB-7g, FR-078: known from the start, so the page can say it before the first wrong answer. */
    @Test
    void saysWhetherTheGameHasPenaltiesBeforeAndAfterTheFirstMove() {
        assertFalse(useCase.execute(PARTICIPANT, ROUND).penaltiesEnabled());
        penalties.on();
        assertTrue(useCase.execute(PARTICIPANT, ROUND).penaltiesEnabled());

        store(played(GameMode.CHALLENGE, A));

        assertTrue(useCase.execute(PARTICIPANT, ROUND).penaltiesEnabled());
        assertEquals(List.of(ROUND, ROUND, ROUND), penalties.asked());
    }

    @Test
    void stillShowsTheAttemptAfterTheRoundEnds() {
        store(played(GameMode.CHALLENGE, A));
        rounds.close();

        PlayerAttemptView view = useCase.execute(PARTICIPANT, ROUND);

        assertEquals(1, view.revision());
    }

    @Test
    void refusesBeforeTheRoundHasStarted() {
        rounds.notStarted();

        var exception = assertThrows(RoundNotStartedException.class, () -> useCase.execute(PARTICIPANT, ROUND));

        assertEquals("This round hasn't started yet.", exception.getMessage());
        assertEquals(0, attempts.loads(), "nothing is read for a round that hasn't started");
        assertEquals(0, roundProblems.lookups(), "the graph stays hidden");
        assertEquals(List.of(), penalties.asked());
    }

    @Test
    void anUnknownRoundWithNoSavedAttemptIsNotFound() {
        var exception = assertThrows(AttemptNotFoundException.class,
                () -> useCase.execute(PARTICIPANT, OTHER_ROUND));

        assertEquals("We couldn't find your game.", exception.getMessage());
    }

    @Test
    void asksAboutTheRoundAtTheServerTime() {
        useCase.execute(PARTICIPANT, ROUND);

        assertEquals(List.of(new Question(ROUND, NOW)), rounds.askedIfStarted());
        assertEquals(List.of(), rounds.asked(), "a read does not need the round to be open");
    }

    @ParameterizedTest
    @ValueSource(longs = { 0, -1, Long.MIN_VALUE })
    void rejectsNonPositiveIds(long id) {
        var participant = assertThrows(InvalidAttemptRequestException.class, () -> useCase.execute(id, ROUND));
        var round = assertThrows(InvalidAttemptRequestException.class, () -> useCase.execute(PARTICIPANT, id));

        assertEquals("Participant ID must be positive", participant.getMessage());
        assertEquals("Round ID must be positive", round.getMessage());
        assertEquals(List.of(), rounds.askedIfStarted());
    }

    @Test
    void rejectsMissingDependencies() {
        assertThrows(IllegalArgumentException.class,
                () -> new GetPlayerAttemptUseCase(null, roundProblems, rounds, penalties, clock));
        assertThrows(IllegalArgumentException.class,
                () -> new GetPlayerAttemptUseCase(attempts, null, rounds, penalties, clock));
        assertThrows(IllegalArgumentException.class,
                () -> new GetPlayerAttemptUseCase(attempts, roundProblems, null, penalties, clock));
        assertThrows(IllegalArgumentException.class,
                () -> new GetPlayerAttemptUseCase(attempts, roundProblems, rounds, null, clock));
        assertThrows(IllegalArgumentException.class,
                () -> new GetPlayerAttemptUseCase(attempts, roundProblems, rounds, penalties, null));
    }

    private static SubmitFinalAnswer answer(PlayerAttempt attempt, FinalAnswer answer) {
        return new SubmitFinalAnswer(newId(), attempt.revision(), attempt.head(), answer);
    }

    private PlayerAttempt store(PlayerAttempt attempt) {
        attempts.add(KEY, attempt);
        return attempt;
    }
}
