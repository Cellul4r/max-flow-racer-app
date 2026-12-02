package io.github.cellul4r.max_flow_racer.gameplay.domain.validation.structure;

import static io.github.cellul4r.max_flow_racer.gameplay.domain.GameplayFixtures.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.cellul4r.max_flow_racer.gameplay.domain.move.AugmentationMove;
import io.github.cellul4r.max_flow_racer.gameplay.domain.move.ResidualEdit;
import io.github.cellul4r.max_flow_racer.problem.domain.graph.FlowNetwork;
import io.github.cellul4r.max_flow_racer.problem.domain.residual.ResidualEdgeId;

/**
 * Structural checks only: they run in both modes and never judge whether the
 * numbers are right (that is GP-2's Guided Mode checker). Network: S=1, 2, 3,
 * T=4 from {@code GameplayFixtures}.
 */
class MoveStructureCheckerTest {
    private final FlowNetwork network = network();
    private final MoveStructureChecker checker = new MoveStructureChecker();

    // ---- accepted moves ----

    @Test
    void acceptsAPathOfForwardEdgesFromSToT() {
        assertDoesNotThrow(() -> checker.check(network, move(List.of(forward(1), forward(4)), 2)));
    }

    @Test
    void acceptsAPathThroughABackwardEdgeEvenWhenThatEdgeHasNoCapacityYet() {
        // Edge 3->2 is a backward edge with capacity 0 at the start: structurally fine, GP-2 judges it.
        assertDoesNotThrow(() -> checker.check(network,
                move(List.of(forward(2), backward(3), forward(4)), 1)));
    }

    @Test
    void acceptsEmptyEditsAndEditsOffThePathBecauseCorrectnessIsNotStructural() {
        assertDoesNotThrow(() -> checker.check(network, new AugmentationMove(
                List.of(forward(1), forward(4)), 2, List.of())));
        assertDoesNotThrow(() -> checker.check(network, new AugmentationMove(
                List.of(forward(1), forward(4)), 2, List.of(new ResidualEdit(forward(5), 0)))));
    }

    // ---- one test per rule, exact message ----

    @Test
    void rejectsAnEmptyPath() {
        assertRejected(move(List.of(), 1), "Select a path from S to T.");
    }

    @Test
    void rejectsAPathOrEditWithAnEdgeOutsideTheProblem() {
        assertRejected(move(List.of(forward(1), forward(99)), 1),
                "The move uses an edge that is not part of this problem.");
        assertRejected(new AugmentationMove(List.of(forward(1), forward(4)), 1,
                        List.of(new ResidualEdit(backward(99), 1))),
                "The move uses an edge that is not part of this problem.");
    }

    @Test
    void rejectsAPathThatDoesNotStartAtS() {
        assertRejected(move(List.of(forward(3), forward(5)), 1), "The path must start at S.");
    }

    @Test
    void rejectsAPathWithAGapAndNamesTheEdgeAndWhereItShouldStart() {
        assertRejected(move(List.of(forward(1), forward(5)), 1), "Edge 3->T does not continue from 2.");
    }

    @Test
    void rejectsAPathThatVisitsANodeTwice() {
        assertRejected(move(List.of(forward(1), forward(3), backward(3), forward(4)), 1),
                "The path visits 2 more than once.");
        assertRejected(move(List.of(forward(1), backward(1), forward(2), forward(5)), 1),
                "The path visits S more than once.");
    }

    @Test
    void rejectsAPathThatDoesNotEndAtT() {
        assertRejected(move(List.of(forward(1), forward(3)), 1), "The path must end at T.");
    }

    @ParameterizedTest
    @ValueSource(ints = { 0, -1, 10_000, Integer.MIN_VALUE, Integer.MAX_VALUE })
    void rejectsABottleneckOutsideOneTo9999(int bottleneck) {
        assertRejected(move(List.of(forward(1), forward(4)), bottleneck),
                "The bottleneck must be a whole number from 1 to 9,999.");
    }

    @ParameterizedTest
    @ValueSource(ints = { 1, 9_999 })
    void acceptsTheBottleneckLimits(int bottleneck) {
        assertDoesNotThrow(() -> checker.check(network, move(List.of(forward(1), forward(4)), bottleneck)));
    }

    @ParameterizedTest
    @ValueSource(ints = { -1, 10_000, Integer.MIN_VALUE, Integer.MAX_VALUE })
    void rejectsAnEditedCapacityOutsideZeroTo9999AndNamesTheEdge(int capacity) {
        assertRejected(withEdits(new ResidualEdit(backward(1), capacity)),
                "Edge 2->S must be a whole number from 0 to 9,999.");
    }

    @ParameterizedTest
    @ValueSource(ints = { 0, 9_999 })
    void acceptsTheEditedCapacityLimits(int capacity) {
        assertDoesNotThrow(() -> checker.check(network, withEdits(new ResidualEdit(backward(1), capacity))));
    }

    @Test
    void rejectsAResidualEdgeEditedTwice() {
        assertRejected(withEdits(new ResidualEdit(backward(1), 2), new ResidualEdit(backward(1), 3)),
                "Edge 2->S is edited more than once.");
    }

    // ---- order and arguments ----

    @Test
    void reportsOnlyTheFirstProblemInRuleOrder() {
        assertRejected(move(List.of(), 0), "Select a path from S to T.");
        assertRejected(move(List.of(forward(99)), 0), "The move uses an edge that is not part of this problem.");
        assertRejected(move(List.of(forward(1), forward(3)), 0), "The path must end at T.");
        assertRejected(new AugmentationMove(List.of(forward(1), forward(4)), 0,
                        List.of(new ResidualEdit(forward(1), -1))),
                "The bottleneck must be a whole number from 1 to 9,999.");
    }

    @Test
    void rejectsMissingArguments() {
        AugmentationMove valid = move(List.of(forward(1), forward(4)), 2);
        assertThrows(IllegalArgumentException.class, () -> checker.check(null, valid));
        assertThrows(IllegalArgumentException.class, () -> checker.check(network, null));
    }

    private void assertRejected(AugmentationMove move, String message) {
        var failure = assertThrows(InvalidMoveException.class, () -> checker.check(network, move));
        assertEquals(message, failure.getMessage());
    }

    private static AugmentationMove move(List<ResidualEdgeId> path, int bottleneck) {
        return new AugmentationMove(path, bottleneck, List.of());
    }

    private static AugmentationMove withEdits(ResidualEdit... edits) {
        return new AugmentationMove(List.of(forward(1), forward(4)), 2, List.of(edits));
    }
}
