package io.github.cellul4r.max_flow_racer.gameplay.domain.attempt;

import static io.github.cellul4r.max_flow_racer.gameplay.domain.GameplayFixtures.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameMode;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.ClientActionId;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.MoveToStep;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.RedoAugmentation;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.RestartAttempt;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.SubmitAugmentation;
import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.command.UndoAugmentation;
import io.github.cellul4r.max_flow_racer.gameplay.domain.move.AugmentationMove;
import io.github.cellul4r.max_flow_racer.gameplay.domain.move.PlayerSnapshot;
import io.github.cellul4r.max_flow_racer.gameplay.domain.move.ResidualEdit;
import io.github.cellul4r.max_flow_racer.gameplay.domain.validation.ChallengeMoveValidation;
import io.github.cellul4r.max_flow_racer.gameplay.domain.validation.MoveValidation;
import io.github.cellul4r.max_flow_racer.gameplay.domain.validation.guided.GuidedMoveValidation;
import io.github.cellul4r.max_flow_racer.gameplay.domain.validation.guided.IncorrectMoveException;
import io.github.cellul4r.max_flow_racer.gameplay.domain.validation.structure.InvalidMoveException;
import io.github.cellul4r.max_flow_racer.gameplay.domain.validation.structure.MoveStructureChecker;
import io.github.cellul4r.max_flow_racer.problem.domain.residual.ResidualEdgeId;

/**
 * The attempt aggregate: revisions, retries, stale clients, modes, and the
 * history actions from GAMEPLAY-CORE US2 and US4. Network: S=1, 2, 3, T=4
 * from {@code GameplayFixtures}.
 */
class PlayerAttemptTest {
    private final MoveValidation challenge = new ChallengeMoveValidation(new MoveStructureChecker());
    private final MoveValidation guided = new GuidedMoveValidation(new MoveStructureChecker());
    private final PlayerAttempt attempt = PlayerAttempt.start(network(), GameMode.CHALLENGE);

    // Well-formed Challenge moves with different typed values, so their snapshots differ.
    private static final AugmentationMove A = move(List.of(forward(1), forward(4)), new ResidualEdit(forward(1), 2));
    private static final AugmentationMove B = move(List.of(forward(2), forward(5)), new ResidualEdit(forward(2), 1));
    private static final AugmentationMove C = move(List.of(forward(1), forward(4)), new ResidualEdit(backward(1), 99));
    private static final AugmentationMove D = move(List.of(forward(2), forward(5)), new ResidualEdit(forward(5), 0));

    // ---- US2: Undo, Redo, branching ----

    @Test
    void everyAcceptedChangeAdvancesTheRevisionAndUndoRestoresTheExactEarlierSnapshot() {
        submit(A);
        AttemptReply afterB = submit(B);
        AttemptReply afterC = submit(C);
        assertEquals(3, afterC.revision());

        AttemptReply undone = attempt.undo(new UndoAugmentation(newId(), 3));
        assertEquals(4, undone.revision(), "Undo moves the revision forward, never back");
        assertEquals(afterB.head(), undone.head());
        assertEquals(afterB.snapshot(), undone.snapshot());

        AttemptReply redone = attempt.redo(new RedoAugmentation(newId(), 4));
        assertEquals(5, redone.revision());
        assertEquals(afterC.snapshot(), redone.snapshot());
        assertEquals(99, redone.snapshot().capacityOf(backward(1)), "a wrong Challenge value comes back exactly");

        assertRejectedWithoutChange(() -> attempt.redo(new RedoAugmentation(newId(), 5)), "Nothing to redo.");
    }

    @Test
    void undoTwiceThenRedoTwiceReturnsToTheSameMove() {
        submit(A);
        submit(B);
        AttemptReply afterC = submit(C);
        attempt.undo(new UndoAugmentation(newId(), 3));
        attempt.undo(new UndoAugmentation(newId(), 4));
        attempt.redo(new RedoAugmentation(newId(), 5));
        AttemptReply back = attempt.redo(new RedoAugmentation(newId(), 6));

        assertEquals(afterC.head(), back.head());
        assertEquals(afterC.snapshot(), back.snapshot());
    }

    @Test
    void aNewMoveAfterUndoBranchesAndTheUndoneMoveNeverReturns() {
        submit(A);
        submit(B);
        submit(C);
        attempt.undo(new UndoAugmentation(newId(), 3));
        submit(D);

        assertEquals(List.of(new StepId(1), new StepId(2), new StepId(4)), visibleSteps());
        assertRejectedWithoutChange(() -> attempt.redo(new RedoAugmentation(newId(), 5)), "Nothing to redo.");
        assertRejectedWithoutChange(() -> attempt.moveTo(new MoveToStep(newId(), 5, Optional.of(new StepId(3)))),
                "That move is not in your history.");
    }

    @Test
    void undoWithNothingToUndoIsRejected() {
        assertRejectedWithoutChange(() -> attempt.undo(new UndoAugmentation(newId(), 0)), "Nothing to undo.");
    }

    // ---- US4: move to any listed step ----

    @Test
    void movesBackSeveralStepsAndForwardAgainWithOneRevisionEach() {
        AttemptReply afterA = submit(A);
        submit(B);
        submit(C);
        AttemptReply afterD = submit(D);

        AttemptReply atA = attempt.moveTo(new MoveToStep(newId(), 4, afterA.head()));
        assertEquals(5, atA.revision());
        assertEquals(afterA.snapshot(), atA.snapshot());
        assertEquals(List.of(false, true, true, true), undoneFlags());

        AttemptReply atD = attempt.moveTo(new MoveToStep(newId(), 5, afterD.head()));
        assertEquals(6, atD.revision());
        assertEquals(afterD.snapshot(), atD.snapshot());
    }

    @Test
    void movingToStartShowsTheOriginalGraphAndKeepsRedo() {
        submit(A);
        AttemptReply atStart = attempt.moveTo(new MoveToStep(newId(), 1, Optional.empty()));

        assertEquals(Optional.empty(), atStart.head());
        assertEquals(PlayerSnapshot.initial(network()), atStart.snapshot());
        assertEquals(Optional.of(new StepId(1)), attempt.redo(new RedoAugmentation(newId(), 2)).head());
    }

    @Test
    void movingToTheCurrentOrAnUnknownStepIsRejected() {
        AttemptReply afterA = submit(A);

        assertRejectedWithoutChange(() -> attempt.moveTo(new MoveToStep(newId(), 1, afterA.head())),
                "You are already at that move.");
        assertRejectedWithoutChange(() -> attempt.moveTo(new MoveToStep(newId(), 1, Optional.of(new StepId(7)))),
                "That move is not in your history.");
    }

    @Test
    void historyRowsShowOnlyWhatThePlayerEntered() {
        submit(A);
        submit(B);
        attempt.undo(new UndoAugmentation(newId(), 2));

        assertEquals(List.of(
                new HistoryEntry(1, new StepId(1), A, true, false),
                new HistoryEntry(2, new StepId(2), B, false, true)), attempt.visibleHistory());
    }

    // ---- Restart ----

    @Test
    void restartInChallengeModeReturnsToTheOriginalGraphAndClearsRedo() {
        submit(A);
        submit(B);
        attempt.undo(new UndoAugmentation(newId(), 2));

        AttemptReply restarted = attempt.restart(new RestartAttempt(newId(), 3));

        assertEquals(4, restarted.revision());
        assertEquals(Optional.empty(), restarted.head());
        assertEquals(PlayerSnapshot.initial(network()), restarted.snapshot());
        assertEquals(List.of(), attempt.visibleHistory());
        assertRejectedWithoutChange(() -> attempt.redo(new RedoAugmentation(newId(), 4)), "Nothing to redo.");
    }

    @Test
    void restartInGuidedModeIsRejected() {
        PlayerAttempt guidedAttempt = PlayerAttempt.start(network(), GameMode.GUIDED);
        guidedAttempt.submit(new SubmitAugmentation(newId(), 0, Optional.empty(), rightFirstMove()), guided);

        var failure = assertThrows(HistoryActionRejectedException.class,
                () -> guidedAttempt.restart(new RestartAttempt(newId(), 1)));
        assertEquals("Restart is only available in Challenge Mode.", failure.getMessage());
        assertEquals(1, guidedAttempt.revision());
    }

    // ---- stale clients ----

    @Test
    void aStaleRevisionIsRejectedAndChangesNothing() {
        submit(A);

        var failure = assertThrows(StaleAttemptException.class,
                () -> attempt.undo(new UndoAugmentation(newId(), 0)));
        assertEquals("Your game has changed. Reload to continue.", failure.getMessage());
        assertEquals(1, attempt.revision());
        assertEquals(Optional.of(new StepId(1)), attempt.head());
    }

    @Test
    void aMoveFromAStaleHeadIsRejectedAndChangesNothing() {
        submit(A);
        attempt.undo(new UndoAugmentation(newId(), 1));

        // Revision 2 is current, but this tab still thinks it is at step 1.
        assertThrows(StaleAttemptException.class, () -> attempt.submit(
                new SubmitAugmentation(newId(), 2, Optional.of(new StepId(1)), B), challenge));
        assertEquals(2, attempt.revision());
        assertEquals(1, attempt.allSteps().size());
    }

    // ---- retries (idempotency) ----

    @Test
    void aRetriedActionGetsTheSameReplyWithoutASecondStep() {
        SubmitAugmentation command = new SubmitAugmentation(newId(), 0, Optional.empty(), A);
        AttemptReply first = attempt.submit(command, challenge);
        submit(B);   // the state moves on after the lost reply

        AttemptReply retried = attempt.submit(command, challenge);

        assertEquals(first, retried);
        assertEquals(2, attempt.revision());
        assertEquals(2, attempt.allSteps().size());
    }

    @Test
    void reusingAnActionIdForADifferentActionIsRejected() {
        ClientActionId id = newId();
        attempt.submit(new SubmitAugmentation(id, 0, Optional.empty(), A), challenge);

        assertThrows(ClientActionIdReusedException.class, () -> attempt.undo(new UndoAugmentation(id, 1)));
        assertEquals(1, attempt.revision());
    }

    // ---- validation per mode ----

    @Test
    void aWrongMoveInGuidedModeChangesNothing() {
        PlayerAttempt guidedAttempt = PlayerAttempt.start(network(), GameMode.GUIDED);
        AugmentationMove wrongBottleneck = new AugmentationMove(List.of(forward(1), forward(4)), 3, List.of());

        assertThrows(IncorrectMoveException.class, () -> guidedAttempt.submit(
                new SubmitAugmentation(newId(), 0, Optional.empty(), wrongBottleneck), guided));
        assertEquals(0, guidedAttempt.revision());
        assertEquals(Optional.empty(), guidedAttempt.head());
        assertEquals(List.of(), List.copyOf(guidedAttempt.allSteps()));
    }

    @Test
    void aMalformedMoveChangesNothingInEitherMode() {
        AugmentationMove malformed = new AugmentationMove(List.of(forward(1), forward(3)), 1, List.of());

        assertThrows(InvalidMoveException.class, () -> attempt.submit(
                new SubmitAugmentation(newId(), 0, Optional.empty(), malformed), challenge));
        assertEquals(0, attempt.revision());
    }

    @Test
    void aWrongMoveInChallengeModeIsSavedExactlyAsTyped() {
        AttemptReply saved = submit(C);

        assertEquals(1, saved.revision());
        assertEquals(99, saved.snapshot().capacityOf(backward(1)));
        assertEquals(saved.snapshot(), attempt.currentSnapshot());
    }

    @Test
    void undoAndRedoWorkInGuidedModeToo() {
        PlayerAttempt guidedAttempt = PlayerAttempt.start(network(), GameMode.GUIDED);
        AttemptReply first = guidedAttempt.submit(
                new SubmitAugmentation(newId(), 0, Optional.empty(), rightFirstMove()), guided);

        assertEquals(Optional.empty(), guidedAttempt.undo(new UndoAugmentation(newId(), 1)).head());
        assertEquals(first.snapshot(), guidedAttempt.redo(new RedoAugmentation(newId(), 2)).snapshot());
    }

    @Test
    void rejectsMissingInput() {
        assertAll(
                () -> assertThrows(IllegalArgumentException.class, () -> PlayerAttempt.start(null, GameMode.GUIDED)),
                () -> assertThrows(IllegalArgumentException.class, () -> PlayerAttempt.start(network(), null)),
                () -> assertThrows(IllegalArgumentException.class, () -> attempt.undo(null)),
                () -> assertThrows(IllegalArgumentException.class, () -> attempt.submit(
                        new SubmitAugmentation(newId(), 0, Optional.empty(), A), null)));
        assertEquals(AttemptStatus.SOLVING, attempt.status());
    }

    // ---- helpers ----

    private AttemptReply submit(AugmentationMove move) {
        return attempt.submit(new SubmitAugmentation(newId(), attempt.revision(), attempt.head(), move), challenge);
    }

    private void assertRejectedWithoutChange(Executable action, String message) {
        long revision = attempt.revision();
        Optional<StepId> head = attempt.head();
        var failure = assertThrows(HistoryActionRejectedException.class, action);
        assertEquals(message, failure.getMessage());
        assertEquals(revision, attempt.revision());
        assertEquals(head, attempt.head());
    }

    private List<StepId> visibleSteps() {
        return attempt.visibleHistory().stream().map(HistoryEntry::step).toList();
    }

    private List<Boolean> undoneFlags() {
        return attempt.visibleHistory().stream().map(HistoryEntry::undone).toList();
    }

    private static ClientActionId newId() {
        return new ClientActionId(UUID.randomUUID());
    }

    private static AugmentationMove move(List<ResidualEdgeId> path, ResidualEdit edit) {
        return new AugmentationMove(path, 1, List.of(edit));
    }

    /** The exactly right first move S->2->T with bottleneck 2, accepted in Guided Mode. */
    private static AugmentationMove rightFirstMove() {
        return new AugmentationMove(List.of(forward(1), forward(4)), 2, List.of(
                new ResidualEdit(forward(1), 1), new ResidualEdit(backward(1), 2),
                new ResidualEdit(forward(4), 0), new ResidualEdit(backward(4), 2)));
    }
}
