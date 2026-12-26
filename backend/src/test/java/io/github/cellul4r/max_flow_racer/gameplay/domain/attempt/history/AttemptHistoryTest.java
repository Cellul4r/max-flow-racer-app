package io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.history;

import static io.github.cellul4r.max_flow_racer.gameplay.domain.GameplayFixtures.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import io.github.cellul4r.max_flow_racer.gameplay.domain.move.AugmentationMove;
import io.github.cellul4r.max_flow_racer.gameplay.domain.move.PlayerSnapshot;
import io.github.cellul4r.max_flow_racer.gameplay.domain.move.ResidualEdit;

/**
 * Pure navigation: the stored steps, the head (where the player is) and the
 * tail (the furthest step on the visible line). No revisions, modes, or
 * retries here; the history never checks whether a move is right.
 */
class AttemptHistoryTest {
    private final AttemptHistory start = AttemptHistory.start(network());

    // Three different moves; the history stores whatever the player typed.
    private static final AugmentationMove A = move(new ResidualEdit(forward(1), 2));
    private static final AugmentationMove B = move(new ResidualEdit(forward(2), 1));
    private static final AugmentationMove C = move(new ResidualEdit(backward(1), 99));
    private static final AugmentationMove D = move(new ResidualEdit(forward(5), 0));

    @Test
    void startsAtStartWithTheOriginalResidualGraphAndAnEmptyLine() {
        assertEquals(Optional.empty(), start.head());
        assertEquals(Optional.empty(), start.tail());
        assertEquals(PlayerSnapshot.initial(network()), start.headSnapshot());
        assertEquals(List.of(), start.visibleHistory());
    }

    @Test
    void eachNewMoveBecomesHeadAndTailWithItsParentAndTheExactSnapshot() {
        AttemptHistory abc = start.append(A).append(B).append(C);

        assertEquals(Optional.of(new StepId(3)), abc.head());
        assertEquals(Optional.of(new StepId(3)), abc.tail());
        assertEquals(Optional.of(new StepId(2)), abc.step(new StepId(3)).parent());
        assertEquals(Optional.empty(), abc.step(new StepId(1)).parent());
        PlayerSnapshot expected = PlayerSnapshot.initial(network())
                .withEdits(A.edits()).withEdits(B.edits()).withEdits(C.edits());
        assertEquals(expected, abc.headSnapshot());
        assertEquals(99, abc.headSnapshot().capacityOf(backward(1)), "wrong values are kept exactly as typed");
    }

    @Test
    void undoMovesTheHeadBackAndKeepsTheTailSoTheUndoneMoveCanBeRedone() {
        AttemptHistory ab = start.append(A).append(B);
        AttemptHistory undone = start.append(A).append(B).append(C).undo();

        assertEquals(Optional.of(new StepId(2)), undone.head());
        assertEquals(Optional.of(new StepId(3)), undone.tail());
        assertEquals(ab.headSnapshot(), undone.headSnapshot());

        AttemptHistory redone = undone.redo();
        assertEquals(Optional.of(new StepId(3)), redone.head());
        assertEquals(Optional.of(new StepId(3)), redone.tail());
    }

    @Test
    void undoAtStartAndRedoAtTheTailAreRejected() {
        assertRejected(start::undo, "Nothing to undo.");
        assertRejected(start.append(A)::redo, "Nothing to redo.");
    }

    @Test
    void movesToAnyStepOnTheLineBackwardForwardOrToStart() {
        AttemptHistory abc = start.append(A).append(B).append(C);

        AttemptHistory atA = abc.moveTo(Optional.of(new StepId(1)));
        assertEquals(Optional.of(new StepId(1)), atA.head());
        assertEquals(Optional.of(new StepId(3)), atA.tail());

        assertEquals(Optional.of(new StepId(3)), atA.moveTo(Optional.of(new StepId(3))).head());

        AttemptHistory atStart = abc.moveTo(Optional.empty());
        assertEquals(Optional.empty(), atStart.head());
        assertEquals(Optional.of(new StepId(3)), atStart.tail(), "moving to Start keeps Redo");
        assertEquals(PlayerSnapshot.initial(network()), atStart.headSnapshot());
        assertEquals(Optional.of(new StepId(1)), atStart.redo().head());
    }

    @Test
    void rejectsMovingToTheCurrentStepOrToAStepThatIsNotOnTheLine() {
        AttemptHistory abc = start.append(A).append(B).append(C);
        AttemptHistory branched = abc.undo().append(D);   // C is abandoned

        assertRejected(() -> abc.moveTo(Optional.of(new StepId(3))), "You are already at that move.");
        assertRejected(() -> start.moveTo(Optional.empty()), "You are already at that move.");
        assertRejected(() -> abc.moveTo(Optional.of(new StepId(9))), "That move is not in your history.");
        assertRejected(() -> branched.moveTo(Optional.of(new StepId(3))), "That move is not in your history.");
    }

    @Test
    void aNewMoveAfterUndoStartsANewBranchAndTheUndoneMovesNeverReturn() {
        AttemptHistory branched = start.append(A).append(B).append(C).undo().append(D);

        assertEquals(List.of(new StepId(1), new StepId(2), new StepId(4)), stepsOf(branched.visibleHistory()));
        assertEquals(Optional.of(new StepId(2)), branched.step(new StepId(4)).parent());
        assertEquals(4, branched.allSteps().size(), "the abandoned move is still stored for the record");
        assertRejected(branched::redo, "Nothing to redo.");
    }

    @Test
    void restartGoesBackToStartClearsRedoAndKeepsEveryStoredStep() {
        AttemptHistory restarted = start.append(A).append(B).undo().restart();

        assertEquals(Optional.empty(), restarted.head());
        assertEquals(Optional.empty(), restarted.tail());
        assertEquals(List.of(), restarted.visibleHistory());
        assertEquals(2, restarted.allSteps().size());
        assertRejected(restarted::redo, "Nothing to redo.");

        AttemptHistory afterRestart = restarted.append(D);
        assertEquals(Optional.of(new StepId(3)), afterRestart.head(), "step numbers keep counting");
        assertEquals(Optional.empty(), afterRestart.step(new StepId(3)).parent());
    }

    @Test
    void restartWithNothingOnTheLineIsRejected() {
        assertRejected(start::restart, "Nothing to restart.");
    }

    @Test
    void visibleHistoryNumbersTheLineAndMarksTheCurrentAndUndoneMoves() {
        List<HistoryEntry> entries = start.append(A).append(B).append(C)
                .moveTo(Optional.of(new StepId(1))).visibleHistory();

        assertEquals(List.of(
                new HistoryEntry(1, new StepId(1), A, true, false),
                new HistoryEntry(2, new StepId(2), B, false, true),
                new HistoryEntry(3, new StepId(3), C, false, true)), entries);
    }

    @Test
    void activeMovesRunFromStartToTheHeadAndLeaveOutUndoneAndAbandonedMoves() {
        AttemptHistory branched = start.append(A).append(B).append(C).undo().append(D);   // C abandoned

        assertEquals(List.of(), start.activeMoves());
        assertEquals(List.of(A, B, D), branched.activeMoves());
        assertEquals(List.of(A), branched.moveTo(Optional.of(new StepId(1))).activeMoves(), "B and D are undone");
        assertEquals(List.of(), branched.restart().activeMoves());
    }

    @Test
    void neverChangesAnExistingHistory() {
        AttemptHistory a = start.append(A);
        a.append(B);
        a.undo();

        assertEquals(Optional.of(new StepId(1)), a.head());
        assertEquals(1, a.allSteps().size());
        assertEquals(Optional.empty(), start.head());
    }

    @Test
    void rejectsMissingInput() {
        assertAll(
                () -> assertThrows(IllegalArgumentException.class, () -> AttemptHistory.start(null)),
                () -> assertThrows(IllegalArgumentException.class, () -> start.append(null)),
                () -> assertThrows(IllegalArgumentException.class, () -> start.moveTo(null)));
    }

    private static void assertRejected(org.junit.jupiter.api.function.Executable action, String message) {
        var failure = assertThrows(HistoryActionRejectedException.class, action);
        assertEquals(message, failure.getMessage());
    }

    private static List<StepId> stepsOf(List<HistoryEntry> entries) {
        return entries.stream().map(HistoryEntry::step).toList();
    }

    private static AugmentationMove move(ResidualEdit edit) {
        return new AugmentationMove(List.of(forward(1), forward(4)), 1, List.of(edit));
    }
}
