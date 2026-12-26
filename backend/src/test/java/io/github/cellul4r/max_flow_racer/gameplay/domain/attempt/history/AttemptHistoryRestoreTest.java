package io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.history;

import static io.github.cellul4r.max_flow_racer.gameplay.domain.GameplayFixtures.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Optional;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;

import org.junit.jupiter.api.Named;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import io.github.cellul4r.max_flow_racer.gameplay.domain.move.AugmentationMove;
import io.github.cellul4r.max_flow_racer.gameplay.domain.move.PlayerSnapshot;
import io.github.cellul4r.max_flow_racer.gameplay.domain.move.ResidualEdit;

/**
 * Rebuilding a saved history (LS-3b). A saved step holds its number, its
 * parent, and the move as typed; restore rebuilds each snapshot from its
 * parent's, so the values come back exactly as the player entered them.
 * Network: S=1, 2, 3, T=4 from {@code GameplayFixtures}.
 */
class AttemptHistoryRestoreTest {
    private static final AugmentationMove A = move(new ResidualEdit(forward(1), 2));
    private static final AugmentationMove B = move(new ResidualEdit(forward(2), 1));
    private static final AugmentationMove C = move(new ResidualEdit(backward(1), 99));

    @Test
    void givesTheSnapshotAtStartOrAtAnyStoredStep() {
        // A -> B, Undo, then C: B is abandoned, C is the head.
        AttemptHistory history = AttemptHistory.start(network()).append(A).append(B).undo().append(C);
        PlayerSnapshot afterA = PlayerSnapshot.initial(network()).withEdits(A.edits());

        assertEquals(PlayerSnapshot.initial(network()), history.snapshotAt(Optional.empty()));
        assertEquals(afterA, history.snapshotAt(Optional.of(new StepId(1))));
        assertEquals(afterA.withEdits(B.edits()), history.snapshotAt(Optional.of(new StepId(2))), "abandoned B");
        assertEquals(99, history.snapshotAt(Optional.of(new StepId(3))).capacityOf(backward(1)));
        assertThrows(IllegalArgumentException.class, () -> history.snapshotAt(Optional.of(new StepId(4))));
        assertThrows(IllegalArgumentException.class, () -> history.snapshotAt(null));
    }

    /** Every history shape a player can reach, named for the test report. */
    static Stream<Named<UnaryOperator<AttemptHistory>>> shapes() {
        return Stream.of(
                Named.of("Start only", history -> history),
                Named.of("a straight line", history -> history.append(A).append(B).append(C)),
                Named.of("undone steps (Redo available)", history -> history.append(A).append(B).append(C).undo().undo()),
                Named.of("an abandoned branch", history -> history.append(A).append(B).undo().append(C)),
                Named.of("moved back to Start", history -> history.append(A).append(B).moveTo(Optional.empty())),
                Named.of("after Restart", history -> history.append(A).append(B).restart()),
                Named.of("a new line after Restart", history -> history.append(A).restart().append(B)),
                Named.of("a wrong Challenge value", history -> history.append(C)));
    }

    @ParameterizedTest
    @MethodSource("shapes")
    void restoringTheSavedStepsGivesTheSameHistory(UnaryOperator<AttemptHistory> play) {
        AttemptHistory original = play.apply(AttemptHistory.start(network()));

        AttemptHistory restored = AttemptHistory.restore(network(), saved(original), original.head(), original.tail());

        assertEquals(original, restored);
        assertEquals(original.visibleHistory(), restored.visibleHistory());
        assertEquals(original.headSnapshot(), restored.headSnapshot());
    }

    @Test
    void keepsAWrongChallengeValueExactlyAsTyped() {
        AttemptHistory original = AttemptHistory.start(network()).append(C);

        AttemptHistory restored = AttemptHistory.restore(network(), saved(original), original.head(), original.tail());

        assertEquals(99, restored.headSnapshot().capacityOf(backward(1)), "not corrected");
    }

    @Test
    void aMoveAfterRestoringGetsTheNextNumber() {
        AttemptHistory original = AttemptHistory.start(network()).append(A).append(B).undo();
        AttemptHistory restored = AttemptHistory.restore(network(), saved(original), original.head(), original.tail());

        assertEquals(original.append(C), restored.append(C));
        assertEquals(Optional.of(new StepId(3)), restored.append(C).head());
    }

    @Test
    void acceptsTheSavedStepsInAnyOrder() {
        AttemptHistory original = AttemptHistory.start(network()).append(A).append(B).append(C);
        List<SavedStep> reversed = saved(original).reversed();

        assertEquals(original, AttemptHistory.restore(network(), reversed, original.head(), original.tail()));
    }

    /** Saved data no real history can produce, and the part of the message that names the problem. */
    static Stream<Arguments> damagedHistories() {
        Optional<StepId> start = Optional.empty();
        return Stream.of(
                damaged("a gap in the step numbers", List.of(step(1, 0, A), step(3, 1, B)), at(3), at(3),
                        "numbered 1 to 2"),
                damaged("a repeated step number", List.of(step(1, 0, A), step(1, 0, B)), at(1), at(1),
                        "numbered 1 to 2"),
                damaged("numbers starting at 2", List.of(step(2, 0, A)), at(2), at(2), "numbered 1 to 1"),
                damaged("a step following itself", List.of(step(1, 1, A)), at(1), at(1), "step 1 must follow"),
                damaged("a step following a later one", List.of(step(1, 2, A), step(2, 0, B)), at(1), at(1),
                        "step 1 must follow"),
                damaged("a head that is not stored", List.of(step(1, 0, A)), at(2), at(1), "head 2"),
                damaged("a tail that is not stored", List.of(step(1, 0, A)), start, at(2), "tail 2"),
                damaged("a head while the tail is Start", List.of(step(1, 0, A)), at(1), start, "head 1"),
                damaged("a head off the line", List.of(step(1, 0, A), step(2, 0, B)), at(1), at(2), "head 1"),
                damaged("a path edge outside the problem",
                        List.of(step(1, 0, new AugmentationMove(List.of(forward(9)), 1, List.of()))), at(1), at(1),
                        "step 1 uses"),
                damaged("an edited edge outside the problem",
                        List.of(step(1, 0, move(new ResidualEdit(backward(9), 1)))), at(1), at(1), "step 1 uses"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("damagedHistories")
    void refusesSavedDataNoRealHistoryCanHave(String damage, List<SavedStep> steps, Optional<StepId> head,
            Optional<StepId> tail, String messagePart) {
        var failure = assertThrows(IllegalArgumentException.class,
                () -> AttemptHistory.restore(network(), steps, head, tail));

        assertTrue(failure.getMessage().contains(messagePart), failure.getMessage());
    }

    @Test
    void rejectsMissingInput() {
        List<SavedStep> none = List.of();
        Optional<StepId> start = Optional.empty();

        assertAll(
                () -> assertThrows(IllegalArgumentException.class, () -> AttemptHistory.restore(null, none, start, start)),
                () -> assertThrows(IllegalArgumentException.class, () -> AttemptHistory.restore(network(), null, start, start)),
                () -> assertThrows(IllegalArgumentException.class, () -> AttemptHistory.restore(network(), none, null, start)),
                () -> assertThrows(IllegalArgumentException.class, () -> AttemptHistory.restore(network(), none, start, null)));
    }

    private static Arguments damaged(String damage, List<SavedStep> steps, Optional<StepId> head,
            Optional<StepId> tail, String messagePart) {
        return Arguments.of(damage, steps, head, tail, messagePart);
    }

    /** A saved step; parent 0 means Start. */
    private static SavedStep step(int id, int parent, AugmentationMove move) {
        return new SavedStep(new StepId(id), parent == 0 ? Optional.empty() : Optional.of(new StepId(parent)), move);
    }

    private static Optional<StepId> at(int id) {
        return Optional.of(new StepId(id));
    }

    /** What the step rows give back: no snapshots. */
    static List<SavedStep> saved(AttemptHistory history) {
        return history.allSteps().stream().map(step -> new SavedStep(step.id(), step.parent(), step.move())).toList();
    }

    private static AugmentationMove move(ResidualEdit edit) {
        return new AugmentationMove(List.of(forward(1), forward(4)), 1, List.of(edit));
    }
}
