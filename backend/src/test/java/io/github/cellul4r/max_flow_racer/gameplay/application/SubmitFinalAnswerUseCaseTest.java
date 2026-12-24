package io.github.cellul4r.max_flow_racer.gameplay.application;

import static io.github.cellul4r.max_flow_racer.gameplay.application.AttemptUseCaseFixtures.*;
import static io.github.cellul4r.max_flow_racer.gameplay.domain.GameplayFixtures.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameMode;
import io.github.cellul4r.max_flow_racer.gameplay.application.RecordingPlayerFinishedGateway.Call;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.AttemptNotSolvingException;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.AttemptStatus;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.FinalAnswerReply;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.PlayerAttempt;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.StaleAttemptException;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.SubmitFinalAnswer;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.history.StepId;
import io.github.cellul4r.max_flow_racer.gameplay.domain.finalanswer.FinalAnswer;
import io.github.cellul4r.max_flow_racer.gameplay.domain.finalanswer.FinalAnswerFailure;
import io.github.cellul4r.max_flow_racer.gameplay.domain.finalanswer.InvalidFinalAnswerException;
import io.github.cellul4r.max_flow_racer.gameplay.domain.move.AugmentationMove;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.EdgeId;

/**
 * GAMEPLAY-CORE US3: the player submits the maximum-flow value and a minimum
 * cut. The server marks it at its own time, finishes or counts the attempt,
 * and saves either result. A verified finish then asks whether everyone has
 * finished (FR-044). Network: S=1, 2, 3, T=4 from {@code GameplayFixtures};
 * maximum flow 5.
 */
class SubmitFinalAnswerUseCaseTest {
    private final InMemoryPlayerAttemptRepository attempts = new InMemoryPlayerAttemptRepository();
    private final AttemptActionRunner actions = runner(attempts);
    private final RecordingPlayerFinishedGateway playerFinished = new RecordingPlayerFinishedGateway(attempts);
    private final List<Call> wrongAnswers = new ArrayList<>();
    private final SubmitFinalAnswerUseCase useCase = new SubmitFinalAnswerUseCase(actions, CHECKER, playerFinished,
            roundId -> wrongAnswers.add(new Call(roundId, attempts.saves())));

    @Test
    void aCorrectAnswerFinishesTheAttemptAtTheServerTimeAndIsSaved() {
        PlayerAttempt attempt = store(solved(GameMode.GUIDED));

        FinalAnswerReply reply = useCase.execute(PARTICIPANT, ROUND, answer(attempt, RIGHT));

        assertEquals(new FinalAnswerReply(4, AttemptStatus.VERIFIED_FINISHED, Optional.empty()), reply);
        assertEquals(Optional.of(NOW), attempt.finishedAt(), "the finish time comes from the server clock");
        assertEquals(4, attempts.storedRevision(KEY));
        assertEquals(1, attempts.saves());
    }

    @Test
    void aCorrectAnswerAsksWhetherEveryoneHasFinishedAfterItIsSaved() {
        PlayerAttempt attempt = store(solved(GameMode.GUIDED));

        useCase.execute(PARTICIPANT, ROUND, answer(attempt, RIGHT));

        assertEquals(List.of(new Call(ROUND, 1)), playerFinished.calls(), "asked once, after the one save");
    }

    @Test
    void aWrongAnswerIsReportedAfterItIsSavedAndARightOneIsNot() {
        PlayerAttempt attempt = store(solved(GameMode.GUIDED));

        useCase.execute(PARTICIPANT, ROUND, answer(attempt, WRONG_FLOW));
        assertEquals(List.of(new Call(ROUND, 1)), wrongAnswers, "reported once, after the one save");

        useCase.execute(PARTICIPANT, ROUND, answer(attempt, RIGHT));
        assertEquals(1, wrongAnswers.size());
    }

    @Test
    void aWrongAnswerDoesNotAsk() {
        PlayerAttempt attempt = store(solved(GameMode.GUIDED));

        useCase.execute(PARTICIPANT, ROUND, answer(attempt, WRONG_FLOW));

        assertEquals(1, attempt.incorrectFinalSubmissions());
        assertEquals(List.of(), playerFinished.calls());
    }

    @Test
    void aRetriedWinningAnswerAsksAgain() {
        PlayerAttempt attempt = store(solved(GameMode.GUIDED));
        SubmitFinalAnswer winning = answer(attempt, RIGHT);

        useCase.execute(PARTICIPANT, ROUND, winning);
        useCase.execute(PARTICIPANT, ROUND, winning);

        assertEquals(List.of(new Call(ROUND, 1), new Call(ROUND, 1)), playerFinished.calls(),
                "the retry saves nothing but asks again");
    }

    @Test
    void aFailedCheckReachesThePlayerAndTheirRetryAsksAgain() {
        PlayerAttempt attempt = store(solved(GameMode.GUIDED));
        SubmitFinalAnswer winning = answer(attempt, RIGHT);
        IllegalStateException databaseDown = new IllegalStateException("database unavailable");
        playerFinished.failNextCall(databaseDown);

        var failure = assertThrows(IllegalStateException.class, () -> useCase.execute(PARTICIPANT, ROUND, winning));
        FinalAnswerReply retried = useCase.execute(PARTICIPANT, ROUND, winning);

        assertSame(databaseDown, failure);
        assertEquals(AttemptStatus.VERIFIED_FINISHED, attempts.stored(KEY).orElseThrow().status(),
                "the finish was saved before the check failed");
        assertEquals(new FinalAnswerReply(4, AttemptStatus.VERIFIED_FINISHED, Optional.empty()), retried);
        assertEquals(List.of(new Call(ROUND, 1), new Call(ROUND, 1)), playerFinished.calls());
    }

    @Test
    void challengeModeIsMarkedTheSameWay() {
        PlayerAttempt attempt = store(solved(GameMode.CHALLENGE));

        FinalAnswerReply reply = useCase.execute(PARTICIPANT, ROUND, answer(attempt, RIGHT));

        assertEquals(AttemptStatus.VERIFIED_FINISHED, reply.status());
        assertEquals(1, attempts.saves());
    }

    @Test
    void aWrongAnswerIsCountedSavedAndNamesOnlyTheFirstFailingPart() {
        PlayerAttempt attempt = store(solved(GameMode.GUIDED));

        FinalAnswerReply reply = useCase.execute(PARTICIPANT, ROUND, answer(attempt, WRONG_FLOW));

        assertEquals(new FinalAnswerReply(4, AttemptStatus.SOLVING, Optional.of(FinalAnswerFailure.FLOW)), reply);
        assertEquals(1, attempt.incorrectFinalSubmissions());
        assertEquals(Optional.empty(), attempt.finishedAt());
        assertEquals(4, attempts.storedRevision(KEY), "the count must survive a reload");
        assertEquals(1, attempts.saves());
    }

    @Test
    void aWrongAnswerAsThePlayersFirstActionStartsTheAttemptAndIsCounted() {
        var firstAction = new SubmitFinalAnswerUseCase(runner(attempts, roundIn(GameMode.CHALLENGE)), CHECKER,
                playerFinished, roundId -> { });

        FinalAnswerReply reply = firstAction.execute(PARTICIPANT, ROUND,
                new SubmitFinalAnswer(newId(), 0, Optional.empty(), RIGHT));

        assertEquals(new FinalAnswerReply(1, AttemptStatus.SOLVING, Optional.of(FinalAnswerFailure.FLOW)), reply,
                "no moves yet, so the flow of 5 is not reached");
        assertEquals(1, attempts.stored(KEY).orElseThrow().incorrectFinalSubmissions());
        assertEquals(1, attempts.storedRevision(KEY));
        assertEquals(1, attempts.saves());
    }

    @Test
    void aWrongChallengeMoveSavedWithoutAHintFailsTheAnswerAsMoves() {
        PlayerAttempt attempt = store(played(GameMode.CHALLENGE, C));

        FinalAnswerReply reply = useCase.execute(PARTICIPANT, ROUND, answer(attempt, RIGHT));

        assertEquals(Optional.of(FinalAnswerFailure.MOVES), reply.failure());
        assertEquals(1, attempt.incorrectFinalSubmissions());
        assertEquals(1, attempts.saves());
    }

    @Test
    void aRetriedWrongAnswerIsNeverCountedOrSavedTwice() {
        PlayerAttempt attempt = store(solved(GameMode.GUIDED));
        SubmitFinalAnswer command = answer(attempt, WRONG_FLOW);

        FinalAnswerReply first = useCase.execute(PARTICIPANT, ROUND, command);
        FinalAnswerReply retried = useCase.execute(PARTICIPANT, ROUND, command);

        assertEquals(first, retried);
        assertEquals(1, attempt.incorrectFinalSubmissions());
        assertEquals(1, attempts.saves());
    }

    @Test
    void aRetryOfTheWinningAnswerGetsItsVerdictButANewAnswerIsRejected() {
        PlayerAttempt attempt = store(solved(GameMode.GUIDED));
        SubmitFinalAnswer winning = answer(attempt, RIGHT);
        FinalAnswerReply first = useCase.execute(PARTICIPANT, ROUND, winning);

        FinalAnswerReply retried = useCase.execute(PARTICIPANT, ROUND, winning);
        var exception = assertThrows(AttemptNotSolvingException.class,
                () -> useCase.execute(PARTICIPANT, ROUND, answer(attempt, RIGHT)));

        assertEquals(first, retried);
        assertEquals("This attempt is finished.", exception.getMessage());
        assertEquals(1, attempts.saves());
    }

    @ParameterizedTest
    @EnumSource(GameMode.class)
    void aMalformedAnswerChangesNothing(GameMode mode) {
        PlayerAttempt attempt = store(solved(mode));
        FinalAnswer tooLarge = new FinalAnswer(10_000, Set.of(S), Set.of(new EdgeId(1), new EdgeId(2)));

        var exception = assertThrows(InvalidFinalAnswerException.class,
                () -> useCase.execute(PARTICIPANT, ROUND, answer(attempt, tooLarge)));

        assertEquals("The flow must be between 0 and 9,999.", exception.getMessage());
        assertUnchanged(attempt);
    }

    @Test
    void anAnswerFromAStaleHeadChangesNothing() {
        PlayerAttempt attempt = store(solved(GameMode.GUIDED));
        var stale = new SubmitFinalAnswer(newId(), 3, Optional.of(new StepId(2)), RIGHT);

        assertThrows(StaleAttemptException.class, () -> useCase.execute(PARTICIPANT, ROUND, stale));

        assertUnchanged(attempt);
    }

    @Test
    void rejectsMissingDependencies() {
        assertThrows(IllegalArgumentException.class,
                () -> new SubmitFinalAnswerUseCase(null, CHECKER, playerFinished, roundId -> { }));
        assertThrows(IllegalArgumentException.class,
                () -> new SubmitFinalAnswerUseCase(actions, null, playerFinished, roundId -> { }));
        assertThrows(IllegalArgumentException.class,
                () -> new SubmitFinalAnswerUseCase(actions, CHECKER, null, roundId -> { }));
        assertThrows(IllegalArgumentException.class,
                () -> new SubmitFinalAnswerUseCase(actions, CHECKER, playerFinished, null));
    }

    /** The exact moves that reach the maximum flow, at revision 3 with the head at step 3. */
    private static PlayerAttempt solved(GameMode mode) {
        return played(mode, solution().toArray(AugmentationMove[]::new));
    }

    private static SubmitFinalAnswer answer(PlayerAttempt attempt, FinalAnswer answer) {
        return new SubmitFinalAnswer(newId(), attempt.revision(), attempt.head(), answer);
    }

    private PlayerAttempt store(PlayerAttempt attempt) {
        attempts.add(KEY, attempt);
        return attempt;
    }

    private void assertUnchanged(PlayerAttempt attempt) {
        assertEquals(AttemptStatus.SOLVING, attempt.status());
        assertEquals(0, attempt.incorrectFinalSubmissions(), "a rejected answer is not counted");
        assertEquals(3, attempts.storedRevision(KEY));
        assertEquals(0, attempts.saves());
        assertEquals(List.of(), playerFinished.calls(), "a rejected answer does not ask");
        assertEquals(List.of(), wrongAnswers, "a rejected answer is not a wrong one");
    }
}
