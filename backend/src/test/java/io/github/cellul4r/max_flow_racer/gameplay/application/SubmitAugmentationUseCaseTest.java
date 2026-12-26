package io.github.cellul4r.max_flow_racer.gameplay.application;

import static io.github.cellul4r.max_flow_racer.gameplay.application.AttemptUseCaseFixtures.*;
import static io.github.cellul4r.max_flow_racer.gameplay.domain.GameplayFixtures.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameMode;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.AttemptReply;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.PlayerAttempt;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.StaleAttemptException;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.SubmitAugmentation;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.history.StepId;
import io.github.cellul4r.max_flow_racer.gameplay.domain.move.AugmentationMove;
import io.github.cellul4r.max_flow_racer.gameplay.domain.validation.guided.IncorrectMove;
import io.github.cellul4r.max_flow_racer.gameplay.domain.validation.guided.IncorrectMoveException;
import io.github.cellul4r.max_flow_racer.gameplay.domain.validation.guided.MoveStage;
import io.github.cellul4r.max_flow_racer.gameplay.domain.validation.structure.InvalidMoveException;

/**
 * GAMEPLAY-CORE US1: a player submits a path, its bottleneck, and their
 * residual edits as one move. Network: S=1, 2, 3, T=4 from
 * {@code GameplayFixtures}; the shared load, round, and save steps are covered
 * by {@code AttemptActionRunnerTest}.
 */
class SubmitAugmentationUseCaseTest {
    // S->2->T can carry at most 2, because Edge 2->T has capacity 2.
    private static final AugmentationMove TOO_LARGE_BOTTLENECK = new AugmentationMove(
            List.of(forward(1), forward(4)), 3, List.of());
    private static final AugmentationMove NO_PATH = new AugmentationMove(List.of(), 1, List.of());

    private final InMemoryPlayerAttemptRepository attempts = new InMemoryPlayerAttemptRepository();
    private final AttemptActionRunner actions = runner(attempts);
    private final SubmitAugmentationUseCase useCase = new SubmitAugmentationUseCase(actions, VALIDATIONS);

    @Test
    void challengeModeSavesAWrongButWellFormedMoveExactlyAsTyped() {
        start(GameMode.CHALLENGE);

        AttemptReply reply = useCase.execute(PARTICIPANT, ROUND, firstMove(C));

        assertEquals(1, reply.revision());
        assertEquals(Optional.of(new StepId(1)), reply.head());
        assertEquals(99, reply.snapshot().capacityOf(backward(1)), "the wrong value is kept, not corrected");
        assertEquals(3, reply.snapshot().capacityOf(forward(1)), "an edge the player did not edit keeps its value");
        assertEquals(1, attempts.storedRevision(KEY));
    }

    @Test
    void guidedModeSavesTheExactlyRightMove() {
        start(GameMode.GUIDED);

        AttemptReply reply = useCase.execute(PARTICIPANT, ROUND, firstMove(solution().get(0)));

        assertEquals(1, reply.revision());
        assertEquals(1, reply.snapshot().capacityOf(forward(1)));
        assertEquals(2, reply.snapshot().capacityOf(backward(1)));
        assertEquals(1, attempts.storedRevision(KEY));
    }

    @Test
    void aPlayersFirstChallengeMoveStartsTheAttemptAndIsSavedExactlyAsTyped() {
        var firstAction = new SubmitAugmentationUseCase(runner(attempts, roundIn(GameMode.CHALLENGE)), VALIDATIONS);

        AttemptReply reply = firstAction.execute(PARTICIPANT, ROUND, firstMove(C));

        assertEquals(1, reply.revision());
        assertEquals(99, reply.snapshot().capacityOf(backward(1)), "the wrong value is kept, not corrected");
        assertEquals(1, attempts.storedRevision(KEY));
        assertEquals(1, attempts.saves());
    }

    @Test
    void aPlayersFirstGuidedMoveIsCheckedByTheRoundsMode() {
        var firstAction = new SubmitAugmentationUseCase(runner(attempts, roundIn(GameMode.GUIDED)), VALIDATIONS);

        assertThrows(IncorrectMoveException.class,
                () -> firstAction.execute(PARTICIPANT, ROUND, firstMove(TOO_LARGE_BOTTLENECK)));
        assertEquals(Optional.empty(), attempts.stored(KEY), "a rejected first move starts nothing");

        AttemptReply reply = firstAction.execute(PARTICIPANT, ROUND, firstMove(solution().get(0)));

        assertEquals(1, reply.revision());
        assertEquals(1, attempts.storedRevision(KEY));
        assertEquals(1, attempts.saves());
    }

    @Test
    void guidedModeRejectsAWrongMoveNamingTheEdgeAndSavesNothing() {
        start(GameMode.GUIDED);

        var exception = assertThrows(IncorrectMoveException.class,
                () -> useCase.execute(PARTICIPANT, ROUND, firstMove(TOO_LARGE_BOTTLENECK)));

        assertEquals(new IncorrectMove(MoveStage.BOTTLENECK, Optional.of(forward(4)),
                "Bottleneck 3 is more than Edge 2->T can carry."), exception.incorrectMove());
        assertEquals(0, attempts.storedRevision(KEY));
        assertEquals(0, attempts.saves());
    }

    @Test
    void challengeModeGivesNoHintForTheSameWrongMove() {
        start(GameMode.CHALLENGE);

        AttemptReply reply = useCase.execute(PARTICIPANT, ROUND, firstMove(TOO_LARGE_BOTTLENECK));

        assertEquals(1, reply.revision());
        assertEquals(1, attempts.saves());
    }

    @ParameterizedTest
    @EnumSource(GameMode.class)
    void rejectsAMalformedMoveInEitherModeAndSavesNothing(GameMode mode) {
        start(mode);

        var exception = assertThrows(InvalidMoveException.class,
                () -> useCase.execute(PARTICIPANT, ROUND, firstMove(NO_PATH)));

        assertEquals("Select a path from S to T.", exception.getMessage());
        assertEquals(0, attempts.saves());
    }

    @Test
    void rejectsAMoveFromAStaleRevisionOrHeadAndSavesNothing() {
        start(GameMode.CHALLENGE);
        var staleRevision = new SubmitAugmentation(newId(), 1, Optional.empty(), C);
        var staleHead = new SubmitAugmentation(newId(), 0, Optional.of(new StepId(1)), C);

        assertThrows(StaleAttemptException.class, () -> useCase.execute(PARTICIPANT, ROUND, staleRevision));
        assertThrows(StaleAttemptException.class, () -> useCase.execute(PARTICIPANT, ROUND, staleHead));
        assertEquals(0, attempts.saves());
    }

    @Test
    void aRetriedMoveGetsTheSameReplyWithoutASecondStepOrSave() {
        PlayerAttempt attempt = start(GameMode.CHALLENGE);
        SubmitAugmentation command = firstMove(C);

        AttemptReply first = useCase.execute(PARTICIPANT, ROUND, command);
        AttemptReply retried = useCase.execute(PARTICIPANT, ROUND, command);

        assertEquals(first, retried);
        assertEquals(1, attempt.allSteps().size());
        assertEquals(1, attempts.saves());
    }

    @Test
    void rejectsMissingDependencies() {
        assertThrows(IllegalArgumentException.class, () -> new SubmitAugmentationUseCase(null, VALIDATIONS));
        assertThrows(IllegalArgumentException.class, () -> new SubmitAugmentationUseCase(actions, null));
    }

    private PlayerAttempt start(GameMode mode) {
        PlayerAttempt attempt = played(mode);
        attempts.add(KEY, attempt);
        return attempt;
    }

    private static SubmitAugmentation firstMove(AugmentationMove move) {
        return new SubmitAugmentation(newId(), 0, Optional.empty(), move);
    }
}
